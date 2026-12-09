package com.visionai.parking.domain.slot;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.lot.ParkingLot;
import com.visionai.parking.domain.lot.ParkingLotRepository;
import com.visionai.parking.domain.lot.ParkingZone;
import com.visionai.parking.domain.lot.ParkingZoneRepository;
import com.visionai.parking.domain.occupancy.policy.SlotState;
import com.visionai.parking.domain.slot.dto.SlotRequest;
import com.visionai.parking.domain.slot.dto.SlotResponse;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 주차면 등록과 위치 정보 관리(4.5 (2)).
 *
 * <p>면을 등록할 때 {@link SlotStatus} 행을 **함께** 만든다. 두 표를 따로
 * 두면 "면은 있는데 상태가 없는" 면이 생기고, 그 면은 잔여 공간 집계에서
 * 통째로 빠져 영영 보이지 않는다. 등록 경로를 하나로 묶어 두는 편이 안전하다.</p>
 */
@Service
public class SlotService {

    private final ParkingSlotRepository slotRepository;
    private final SlotStatusRepository statusRepository;
    private final SlotStatusHistoryRepository historyRepository;
    private final ParkingLotRepository lotRepository;
    private final ParkingZoneRepository zoneRepository;

    public SlotService(ParkingSlotRepository slotRepository,
                       SlotStatusRepository statusRepository,
                       SlotStatusHistoryRepository historyRepository,
                       ParkingLotRepository lotRepository,
                       ParkingZoneRepository zoneRepository) {
        this.slotRepository = slotRepository;
        this.statusRepository = statusRepository;
        this.historyRepository = historyRepository;
        this.lotRepository = lotRepository;
        this.zoneRepository = zoneRepository;
    }

    /** 주차면 하나를 등록한다. 상태 행도 같이 만든다. */
    @Transactional
    public SlotResponse register(Long lotId, SlotRequest request) {
        ParkingLot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOT_NOT_FOUND));
        ParkingZone zone = zoneRepository.findById(request.zoneId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ZONE_NOT_FOUND));

        // DB 의 uk_slot_code 가 마지막 그물이지만, 여기서 먼저 막아야
        // 사용자에게 "이미 있는 번호"라는 말을 돌려줄 수 있다. DB 예외를
        // 그대로 올리면 제약 이름이 화면에 노출된다.
        if (slotRepository.existsByLotIdAndSlotCode(lotId, request.slotCode())) {
            throw new BusinessException(ErrorCode.DUPLICATE_SLOT_CODE,
                    "이미 등록된 주차면 번호다: " + request.slotCode());
        }

        ParkingSlot slot = slotRepository.save(new ParkingSlot(
                lot, zone, request.slotCode(), request.slotType(),
                request.polygon(), request.displayOrder()));
        statusRepository.save(new SlotStatus(slot.getId(), lotId,
                zone.getFloor().getFloorNo(), zone.getId(),
                request.slotType()));
        return toResponse(slot);
    }

    /**
     * 면 좌표를 갈아 끼운다. 카메라 재보정 뒤에 부른다.
     *
     * <p>좌표가 바뀌면 그 면의 확정 상태도 믿을 수 없게 된다. 옛 좌표로
     * 점유라고 판정해 둔 면이 새 좌표에서는 빈 면일 수 있다. 그래서 상태를
     * 확인 필요로 돌리고 다음 스캔 3프레임을 기다린다.</p>
     */
    @Transactional
    public SlotResponse updatePolygon(Long lotId, String slotCode,
                                      List<List<Double>> polygon) {
        ParkingSlot slot = slotRepository
                .findByLotIdAndSlotCode(lotId, slotCode)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.SLOT_NOT_FOUND, "주차면이 없다: " + slotCode));
        slot.replacePolygon(polygon);

        OffsetDateTime now = OffsetDateTime.now();
        statusRepository.findBySlotId(slot.getId()).ifPresent(status -> {
            SlotState previous = status.forceState(SlotState.UNCERTAIN, now);
            if (previous != null) {
                historyRepository.save(new SlotStatusHistory(
                        slot.getId(), previous, SlotState.UNCERTAIN, now, null,
                        SlotStatusHistory.Source.RESET, "주차면 좌표 변경"));
            }
        });
        return toResponse(slot);
    }

    /**
     * 면을 쓰지 않도록 내린다. 지우지 않는 이유가 있다.
     *
     * <p>면을 삭제하면 그 면이 등장하는 지난 스캔과 상태 이력이 모두 고아가
     * 된다. 공사로 없앤 면이라도 "지난달 그 면의 점유율"은 여전히 유효한
     * 질문이다. 비활성으로 내리면 집계에서는 빠지고 이력은 남는다.</p>
     */
    @Transactional
    public void deactivate(Long lotId, String slotCode) {
        ParkingSlot slot = slotRepository
                .findByLotIdAndSlotCode(lotId, slotCode)
                .orElseThrow(() -> new BusinessException(ErrorCode.SLOT_NOT_FOUND));
        slot.deactivate();
        statusRepository.deleteById(slot.getId());
    }

    @Transactional(readOnly = true)
    public List<SlotResponse> byZone(Long zoneId) {
        return slotRepository.findByZoneIdOrderByDisplayOrder(zoneId).stream()
                .map(this::toResponse)
                .toList();
    }

    private SlotResponse toResponse(ParkingSlot slot) {
        SlotStatus status = statusRepository.findBySlotId(slot.getId())
                .orElse(null);
        return new SlotResponse(
                slot.getId(), slot.getSlotCode(), slot.getSlotType().name(),
                slot.getSlotType().label(), slot.getSlotPolygon(),
                slot.getDisplayOrder(), slot.isActive(),
                status == null ? SlotState.FREE.name() : status.getState().name(),
                status != null && status.isStraddling(),
                status == null ? null : status.getPlateNumber(),
                status == null ? null : status.getLastIoa(),
                status == null ? null : status.getSinceAt());
    }
}
