package com.visionai.parking.domain.stat;

import com.visionai.parking.domain.event.EntryExitEventRepository;
import com.visionai.parking.domain.occupancy.OccupancyScan;
import com.visionai.parking.domain.occupancy.OccupancyScanRepository;
import com.visionai.parking.domain.occupancy.policy.SlotState;
import com.visionai.parking.domain.slot.SlotStatus;
import com.visionai.parking.domain.slot.SlotStatusRepository;
import com.visionai.parking.domain.stat.dto.MismatchResponse;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 면 상태 집계와 입출차 집계의 불일치를 찾아 기록한다(4.5 (8)).
 *
 * <p>두 숫자는 같은 것을 다른 방법으로 센 값이므로 원칙적으로 같아야 한다.
 * 실제 운영에서는 거의 언제나 다르다. 이때 한쪽을 다른 쪽에 맞춰 덮어쓰고
 * 싶은 유혹이 생기는데, 그 순간 화면은 깨끗해지고 카메라가 고장 났다는
 * 사실도 함께 지워진다.</p>
 *
 * <p>그래서 이 서비스는 차이를 **없애지 않는다.** 재고, 원인을 나누고, 쌓아
 * 둔다. 하루치를 모아 보면 "점심마다 +8 이 난다" 같은 규칙이 드러나고,
 * 그것이 진짜 원인을 가리킨다.</p>
 */
@Service
public class MismatchService {

    private static final Logger log =
            LoggerFactory.getLogger(MismatchService.class);

    /** 최신 스캔이 이보다 오래됐으면 지연으로 본다. */
    private static final Duration STALE_SCAN = Duration.ofMinutes(5);
    /** 이보다 작은 차이는 기록하지 않는다. 늘 1~2 는 흔들린다. */
    private static final int TOLERANCE = 2;

    private final SlotStatusRepository statusRepository;
    private final EntryExitEventRepository eventRepository;
    private final OccupancyScanRepository scanRepository;
    private final OccupancyMismatchRepository mismatchRepository;

    public MismatchService(SlotStatusRepository statusRepository,
                           EntryExitEventRepository eventRepository,
                           OccupancyScanRepository scanRepository,
                           OccupancyMismatchRepository mismatchRepository) {
        this.statusRepository = statusRepository;
        this.eventRepository = eventRepository;
        this.scanRepository = scanRepository;
        this.mismatchRepository = mismatchRepository;
    }

    /**
     * 지금 두 숫자를 재서 어긋나면 기록한다.
     *
     * @return 기록했으면 그 내용, 허용 범위 안이면 빈 값
     */
    @Transactional
    public Optional<MismatchResponse> check(Long lotId, OffsetDateTime asOf) {
        int slotBased = (int) statusRepository
                .countByLotIdAndState(lotId, SlotState.OCCUPIED);
        int eventBased = (int) eventRepository.countParkedAt(lotId, asOf);
        int delta = slotBased - eventBased;

        if (Math.abs(delta) <= TOLERANCE) {
            return Optional.empty();
        }

        OccupancyMismatch.Cause cause = classify(lotId, asOf, delta);
        OccupancyMismatch saved = mismatchRepository.save(new OccupancyMismatch(
                lotId, asOf, slotBased, eventBased, cause, describe(cause)));
        log.warn("점유 불일치 {}건: 면 {} vs 기록 {} → {}",
                delta, slotBased, eventBased, cause);

        return Optional.of(new MismatchResponse(
                saved.getId(), slotBased, eventBased, delta,
                cause.name(), describe(cause), saved.isResolved(), asOf));
    }

    /**
     * 원인을 셋으로 나눈다.
     *
     * <p>순서가 중요하다. 스캔 지연을 **가장 먼저** 본다. 스캔이 밀려 있으면
     * 면 상태 자체가 과거 값이라 방향을 따지는 일이 의미가 없기 때문이다.
     * 지연을 확인하지 않고 부호만 보면, 카메라가 죽은 상황을 '번호판 미인식'
     * 으로 잘못 분류해 엉뚱한 곳을 들여다보게 된다.</p>
     */
    private OccupancyMismatch.Cause classify(Long lotId, OffsetDateTime asOf,
                                             int delta) {
        Optional<OccupancyScan> latest =
                scanRepository.findFirstByLotIdOrderByCapturedAtDesc(lotId);
        if (latest.isEmpty()
                || Duration.between(latest.get().getCapturedAt(), asOf)
                        .compareTo(STALE_SCAN) > 0) {
            return OccupancyMismatch.Cause.SCAN_DELAY;
        }
        if (delta > 0) {
            // 면이 더 찼다 = 들어온 기록이 없는 차가 서 있다
            return OccupancyMismatch.Cause.UNREAD_ENTRY;
        }
        if (delta < 0) {
            // 기록이 더 많다 = 들어왔는데 면에 안 잡힌 차가 있다
            return OccupancyMismatch.Cause.OUTSIDE_SLOT;
        }
        return OccupancyMismatch.Cause.UNKNOWN;
    }

    private String describe(OccupancyMismatch.Cause cause) {
        return switch (cause) {
            case UNREAD_ENTRY ->
                    "면은 찼는데 입차 기록이 없다. 입구 카메라의 번호판 인식률을 본다.";
            case OUTSIDE_SLOT ->
                    "입차 기록은 있는데 면이 안 찼다. 통로 주차이거나 면 판정 미탐이다.";
            case SCAN_DELAY ->
                    "최신 스캔이 5분 넘게 오래됐다. 면 상태가 과거 값이다.";
            case UNKNOWN -> "원인을 특정하지 못했다.";
        };
    }

    /**
     * 범인을 면 단위로 좁힌다.
     *
     * <p>전체 숫자만으로는 어느 면이 문제인지 모른다. 점유로 잡혔는데 번호를
     * 끝내 못 읽은 면이 UNREAD_ENTRY 의 가장 유력한 후보다. 이 목록을 들고
     * 현장에 가면 대개 앞 차에 번호판이 가려 있거나 후면 주차다.</p>
     */
    @Transactional(readOnly = true)
    public List<SlotStatus> suspects(Long lotId) {
        return statusRepository.findOccupiedWithoutPlate(lotId);
    }

    @Transactional(readOnly = true)
    public long openCount(Long lotId) {
        return mismatchRepository.countByLotIdAndResolvedFalse(lotId);
    }

    @Transactional
    public void resolve(Long mismatchId, String note) {
        mismatchRepository.findById(mismatchId)
                .ifPresent(item -> item.resolve(note));
    }
}
