package com.visionai.parking.domain.event;

import com.visionai.parking.domain.occupancy.policy.SlotState;
import com.visionai.parking.domain.slot.ParkingSlot;
import com.visionai.parking.domain.slot.ParkingSlotRepository;
import com.visionai.parking.domain.slot.SlotStatus;
import com.visionai.parking.domain.slot.SlotStatusHistory;
import com.visionai.parking.domain.slot.SlotStatusHistoryRepository;
import com.visionai.parking.domain.slot.SlotStatusRepository;
import com.visionai.parking.domain.vehicle.PlateNumbers;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 입·출차 이벤트로 면 상태를 갱신한다(4.5 (4)).
 *
 * <p>차단기는 카메라보다 먼저 사실을 안다. 출차 이벤트가 들어왔다면 그 차는
 * 이미 나갔고, 그 면은 비었다. 스캔 3프레임(약 6초)을 기다릴 이유가 없다.
 * 그래서 출차는 면 상태를 **즉시** 공실로 돌린다.</p>
 *
 * <p>반대로 입차는 즉시 반영할 수 없다. 들어온 것은 알지만 어느 면에 설지는
 * 아무도 모르기 때문이다. 입차는 기록만 남기고, 몇 분 뒤 점유 판정이 그 면을
 * 찾아 주면 그때 이어 붙인다. 두 이벤트를 대칭으로 다루려는 유혹을 이겨야
 * 하는 자리다.</p>
 */
@Service
public class EventService {

    private static final Logger log = LoggerFactory.getLogger(EventService.class);

    private final EntryExitEventRepository eventRepository;
    private final ParkingSlotRepository slotRepository;
    private final SlotStatusRepository statusRepository;
    private final SlotStatusHistoryRepository historyRepository;

    public EventService(EntryExitEventRepository eventRepository,
                        ParkingSlotRepository slotRepository,
                        SlotStatusRepository statusRepository,
                        SlotStatusHistoryRepository historyRepository) {
        this.eventRepository = eventRepository;
        this.slotRepository = slotRepository;
        this.statusRepository = statusRepository;
        this.historyRepository = historyRepository;
    }

    /** 입차 기록을 남긴다. 면은 아직 모른다. */
    @Transactional
    public EntryExitEvent recordEntry(Long lotId, String plateNumber,
                                      OffsetDateTime at, String gateCode,
                                      BigDecimal confidence) {
        // 1장에서 만든 PlateNumbers 로 정규화한다. 입구 OCR 이 '12가3456' 을
        // '12 가 3456' 으로 돌려주는 일이 흔하고, 그대로 두면 출차 때 같은
        // 차를 못 찾는다.
        String normalized = PlateNumbers.normalize(plateNumber);
        return eventRepository.save(new EntryExitEvent(
                lotId, normalized, EntryExitEvent.EventType.ENTRY, at,
                gateCode, confidence));
    }

    /**
     * 출차 기록을 남기고, 그 차가 서 있던 면을 즉시 비운다.
     *
     * <p>어느 면이었는지는 입차 기록의 {@code matchedSlotId} 가 알려 준다.
     * 끝내 못 찾았다면 면을 건드리지 않는다. 엉뚱한 면을 비우는 것보다
     * 그냥 두고 다음 스캔에 맡기는 쪽이 낫다.</p>
     */
    @Transactional
    public EntryExitEvent recordExit(Long lotId, String plateNumber,
                                     OffsetDateTime at, String gateCode,
                                     BigDecimal confidence) {
        String normalized = PlateNumbers.normalize(plateNumber);
        EntryExitEvent exit = eventRepository.save(new EntryExitEvent(
                lotId, normalized, EntryExitEvent.EventType.EXIT, at,
                gateCode, confidence));

        Optional<EntryExitEvent> entry = eventRepository
                .findFirstByLotIdAndPlateNumberOrderByEventAtDesc(lotId, normalized);
        if (entry.isEmpty() || entry.get().getMatchedSlotId() == null) {
            log.info("출차 {} — 서 있던 면을 알 수 없다. 다음 스캔에 맡긴다.",
                    normalized);
            return exit;
        }

        Long slotId = entry.get().getMatchedSlotId();
        statusRepository.findBySlotId(slotId).ifPresent(status -> {
            SlotState previous = status.forceState(SlotState.FREE, at);
            if (previous != null) {
                historyRepository.save(new SlotStatusHistory(
                        slotId, previous, SlotState.FREE, at, null,
                        SlotStatusHistory.Source.EXIT, "출차 이벤트 반영"));
            }
        });
        return exit;
    }

    /**
     * 점유 판정이 찾아 준 면을 입차 기록에 이어 붙인다.
     *
     * <p>번호판이 그 면에서 읽혔을 때만 부른다. 면이 찼다는 사실만으로는
     * 누구인지 알 수 없고, 추측으로 이어 붙이면 출차 때 엉뚱한 면이 빈다.</p>
     */
    @Transactional
    public boolean matchSlot(Long lotId, String plateNumber, String slotCode) {
        String normalized = PlateNumbers.normalize(plateNumber);
        Optional<ParkingSlot> slot =
                slotRepository.findByLotIdAndSlotCode(lotId, slotCode);
        Optional<EntryExitEvent> entry = eventRepository
                .findFirstByLotIdAndPlateNumberOrderByEventAtDesc(lotId, normalized);
        if (slot.isEmpty() || entry.isEmpty() || !entry.get().isEntry()) {
            return false;
        }
        entry.get().matchSlot(slot.get().getId());
        Optional<SlotStatus> status = statusRepository.findBySlotId(slot.get().getId());
        status.ifPresent(value -> value.attachPlate(normalized));
        return true;
    }
}
