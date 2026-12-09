package com.visionai.parking.domain.occupancy;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.lot.ParkingZone;
import com.visionai.parking.domain.lot.ParkingZoneRepository;
import com.visionai.parking.domain.occupancy.dto.ScanAcceptedResponse;
import com.visionai.parking.domain.occupancy.dto.ScanResultRequest;
import com.visionai.parking.domain.occupancy.dto.SlotResultRequest;
import com.visionai.parking.domain.occupancy.policy.OccupancyThresholds;
import com.visionai.parking.domain.occupancy.policy.SlotState;
import com.visionai.parking.domain.slot.ParkingSlot;
import com.visionai.parking.domain.slot.ParkingSlotRepository;
import com.visionai.parking.domain.slot.SlotStatus;
import com.visionai.parking.domain.slot.SlotStatusHistory;
import com.visionai.parking.domain.slot.SlotStatusHistoryRepository;
import com.visionai.parking.domain.slot.SlotStatusRepository;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 서버가 보낸 점유 판정을 받아 면 상태를 갱신한다.
 *
 * <p>이 클래스가 4.5 의 중심이다. 들어온 판정을 그대로 상태로 쓰지 않는다는
 * 점이 핵심이다. 한 프레임의 판정은 **후보**일 뿐이고, 연속 3프레임이 같아야
 * 확정 상태가 바뀐다. 히스테리시스를 AI 서버가 아니라 업무 서버에도 두는
 * 이유는 두 가지다.</p>
 *
 * <ul>
 *   <li>AI 서버를 다시 띄우면 메모리의 연속 프레임 계산이 날아간다. 상태를
 *       DB 에 들고 있으면 배포 뒤에도 이어 센다.</li>
 *   <li>AI 서버를 여러 대로 늘리면 같은 카메라의 프레임이 서로 다른 서버로
 *       갈 수 있다. 확정 판단은 한곳에서 해야 한다.</li>
 * </ul>
 */
@Service
public class OccupancyService {

    private static final Logger log =
            LoggerFactory.getLogger(OccupancyService.class);

    /** 촬영에서 처리까지 이 시간을 넘기면 스캔 지연으로 본다. */
    private static final long LAG_WARN_SECONDS = 30;

    private final ParkingZoneRepository zoneRepository;
    private final ParkingSlotRepository slotRepository;
    private final SlotStatusRepository statusRepository;
    private final SlotStatusHistoryRepository historyRepository;
    private final OccupancyScanRepository scanRepository;
    private final OccupancyDetectionRepository detectionRepository;
    private final OccupancyThresholds thresholds;

    public OccupancyService(ParkingZoneRepository zoneRepository,
                            ParkingSlotRepository slotRepository,
                            SlotStatusRepository statusRepository,
                            SlotStatusHistoryRepository historyRepository,
                            OccupancyScanRepository scanRepository,
                            OccupancyDetectionRepository detectionRepository) {
        this.zoneRepository = zoneRepository;
        this.slotRepository = slotRepository;
        this.statusRepository = statusRepository;
        this.historyRepository = historyRepository;
        this.scanRepository = scanRepository;
        this.detectionRepository = detectionRepository;
        this.thresholds = OccupancyThresholds.defaults();
    }

    /**
     * 스캔 결과 한 건을 받아 저장하고 면 상태를 갱신한다.
     *
     * <p>트랜잭션 하나로 묶는다. 스캔은 저장됐는데 면 상태가 안 바뀌거나,
     * 상태는 바뀌었는데 이력이 안 남는 중간 상태가 생기면 나중에 어느 쪽을
     * 믿어야 할지 알 수 없다.</p>
     */
    @Transactional
    public ScanAcceptedResponse accept(ScanResultRequest request) {
        ParkingZone zone = zoneRepository.findByCameraId(request.cameraId())
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.ZONE_NOT_FOUND,
                        "등록되지 않은 카메라다: " + request.cameraId()));

        guardTimestamps(request);
        guardDuplicate(request);

        Long lotId = zone.getFloor().getLot().getId();
        OccupancyScan scan = new OccupancyScan(
                lotId, zone.getId(), request.cameraId(), request.capturedAt(),
                request.scannedAt(), request.modelName(),
                request.conditionTag(), request.elapsedMs());
        scan.attachImage(request.imagePath());

        // 면 번호로 한 번에 찾아 두고 반복문 안에서 조회하지 않는다. 면이
        // 10개뿐이어도 2초마다 10번 도는 질의는 하루 43만 번이 된다.
        Map<String, ParkingSlot> slotByCode = new HashMap<>();
        for (ParkingSlot slot : slotRepository
                .findByZoneIdOrderByDisplayOrder(zone.getId())) {
            slotByCode.put(slot.getSlotCode(), slot);
        }

        int occupied = 0;
        int free = 0;
        int uncertain = 0;
        List<String> changed = new ArrayList<>();
        List<OccupancyDetection> detections = new ArrayList<>();

        for (SlotResultRequest result : request.slots()) {
            ParkingSlot slot = slotByCode.get(result.slotCode());
            if (slot == null) {
                // 배치를 고치는 중에 AI 서버가 옛 면 번호를 보낼 수 있다.
                // 통째로 거부하면 멀쩡한 면까지 못 쓰므로 그 면만 건너뛴다.
                log.warn("알 수 없는 주차면을 건너뛴다: {} ({})",
                        result.slotCode(), request.cameraId());
                continue;
            }
            SlotState observed = parseState(result.state());
            switch (observed) {
                case OCCUPIED -> occupied++;
                case FREE -> free++;
                case UNCERTAIN -> uncertain++;
            }

            OccupancyDetection detection = new OccupancyDetection(
                    null, slot.getId(), result.rawIoa(), result.ioa(),
                    observed, result.straddling(), result.merged());
            detection.attachVehicle(result.vehicleBox(), result.detectConf());
            detection.attachPlate(result.plateNumber(), result.plateConf());
            detections.add(detection);

            if (applyToStatus(slot, observed, result, request)) {
                changed.add(result.slotCode());
            }
        }

        scan.applyCounts(occupied, free, uncertain);
        OccupancyScan saved = scanRepository.save(scan);
        // scan_id 는 저장돼야 생기므로 판정 행에 나중에 채운다.
        for (OccupancyDetection detection : detections) {
            detectionRepository.save(withScan(detection, saved.getId()));
        }

        long lag = saved.lagSeconds();
        if (lag > LAG_WARN_SECONDS) {
            log.warn("스캔 지연 {}초: {} — 안내 화면이 과거를 보여 주고 있다",
                    lag, request.cameraId());
        }
        if (!changed.isEmpty()) {
            log.info("{} 상태 변경 {}면: {}", request.cameraId(),
                    changed.size(), changed);
        }

        return new ScanAcceptedResponse(saved.getId(), request.cameraId(),
                occupied + free + uncertain, occupied, free, uncertain,
                changed, lag, OffsetDateTime.now());
    }

    /**
     * 면 하나에 판정을 적용한다.
     *
     * @return 확정 상태가 바뀌었으면 true
     */
    private boolean applyToStatus(ParkingSlot slot, SlotState observed,
                                  SlotResultRequest result,
                                  ScanResultRequest request) {
        SlotStatus status = statusRepository.findBySlotId(slot.getId())
                .orElseGet(() -> statusRepository.save(new SlotStatus(
                        slot.getId(),
                        slot.getLot().getId(),
                        slot.getZone().getFloor().getFloorNo(),
                        slot.getZone().getId(),
                        slot.getSlotType())));

        SlotState previous = status.applyReading(
                observed, thresholds.confirmFrames(), result.ioa(),
                result.straddling(), null, request.capturedAt());

        // 번호판은 상태와 **무관하게** 덧붙인다. 이 호출이 상태를 바꾸지
        // 않는다는 점이 이 장 전체의 약속이다.
        status.attachPlate(result.plateNumber());

        if (previous == null) {
            return false;
        }
        historyRepository.save(new SlotStatusHistory(
                slot.getId(), previous, status.getState(),
                request.capturedAt(), null, SlotStatusHistory.Source.SCAN,
                "연속 " + thresholds.confirmFrames() + "프레임 확정"));
        return true;
    }

    /**
     * 같은 프레임이 두 번 들어오는 것을 막는다.
     *
     * <p>카메라 쪽 재전송이나 네트워크 중복으로 같은 촬영 시각의 결과가 두 번
     * 들어오면, 히스테리시스가 한 프레임을 두 번 세어 3프레임 확정이 사실상
     * 2프레임이 된다. 깜박임을 막으려고 둔 장치가 조용히 무력해진다.</p>
     */
    private void guardDuplicate(ScanResultRequest request) {
        if (scanRepository.existsByCameraIdAndCapturedAt(
                request.cameraId(), request.capturedAt())) {
            throw new BusinessException(ErrorCode.DUPLICATE_SCAN,
                    request.cameraId() + " 의 " + request.capturedAt()
                            + " 프레임은 이미 처리했다.");
        }
    }

    /**
     * 시각의 앞뒤가 맞는지 본다.
     *
     * <p>카메라 시계가 앞서 있으면 미래 시각 스캔이 들어오고, 그 한 건이
     * 영원히 '최신'이 되어 이후 정상 스캔을 모두 과거로 만든다. 안내 화면이
     * 어제 상태에서 멈춘다. DB 에도 CHECK 가 있지만 여기서 먼저 막아야
     * 어느 카메라가 범인인지 로그에 남는다.</p>
     */
    private void guardTimestamps(ScanResultRequest request) {
        if (request.capturedAt().isAfter(request.scannedAt())) {
            throw new BusinessException(ErrorCode.SCAN_TIME_INVALID,
                    "촬영 시각이 분석 시각보다 늦다: " + request.cameraId());
        }
        Duration ahead = Duration.between(OffsetDateTime.now(),
                request.scannedAt());
        if (ahead.toMinutes() > 1) {
            throw new BusinessException(ErrorCode.SCAN_TIME_INVALID,
                    request.cameraId() + " 의 시계가 "
                            + ahead.toMinutes() + "분 앞서 있다.");
        }
    }

    private SlotState parseState(String value) {
        try {
            return SlotState.valueOf(value);
        } catch (IllegalArgumentException error) {
            // STRADDLING 을 상태로 보내려는 시도가 여기서 막힌다. 선 침범은
            // 상태가 아니라 표시이며 straddling 필드로 와야 한다.
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "알 수 없는 점유 상태다: " + value);
        }
    }

    private OccupancyDetection withScan(OccupancyDetection source,
                                        Long scanId) {
        OccupancyDetection detection = new OccupancyDetection(
                scanId, source.getSlotId(), source.getRawIoa(),
                source.getIoa(), source.getState(), source.isStraddling(),
                source.isMerged());
        detection.attachVehicle(source.getVehicleBox(),
                source.getDetectConfidence());
        detection.attachPlate(source.getPlateNumber(),
                source.getPlateConfidence());
        return detection;
    }

    /**
     * 카메라를 점검하거나 재보정한 뒤 그 구역의 확정 상태를 초기화한다.
     *
     * <p>옛 좌표로 쌓은 연속 프레임 기록을 그대로 두면 새 좌표의 첫 판정이
     * 곧바로 확정돼 버린다. 3프레임을 처음부터 다시 세게 하는 편이 안전하다.</p>
     */
    @Transactional
    public int resetZone(Long zoneId, String reason) {
        List<SlotStatus> statuses = statusRepository.findByZoneId(zoneId);
        OffsetDateTime now = OffsetDateTime.now();
        int reset = 0;
        for (SlotStatus status : statuses) {
            SlotState previous = status.forceState(SlotState.UNCERTAIN, now);
            if (previous != null) {
                historyRepository.save(new SlotStatusHistory(
                        status.getSlotId(), previous, SlotState.UNCERTAIN,
                        now, null, SlotStatusHistory.Source.RESET, reason));
                reset++;
            }
        }
        log.info("구역 {} 상태 초기화: {}면 ({})", zoneId, reset, reason);
        return reset;
    }
}
