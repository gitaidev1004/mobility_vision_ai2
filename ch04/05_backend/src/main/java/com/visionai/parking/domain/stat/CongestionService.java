package com.visionai.parking.domain.stat;

import com.visionai.parking.domain.lot.ParkingFloor;
import com.visionai.parking.domain.lot.ParkingFloorRepository;
import com.visionai.parking.domain.slot.SlotStatusRepository;
import com.visionai.parking.domain.slot.SlotType;
import com.visionai.parking.domain.stat.dto.FloorCongestionResponse;
import com.visionai.parking.domain.stat.dto.LotSummaryResponse;
import com.visionai.parking.domain.stat.dto.TypeAvailabilityResponse;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 잔여 공간과 층별 혼잡도를 계산한다.
 *
 * <p>집계를 자바로 끌어와 세지 않는다. 면이 3만 개인 운영사 화면에서 3만 행을
 * 영속성 컨텍스트에 올리면 그것만으로 수백 밀리초가 든다. {@code count(*)
 * FILTER} 로 DB 가 세게 하면 돌아오는 것은 층 수만큼의 행뿐이다.</p>
 *
 * <p>보류(UNCERTAIN)를 잔여로 세지 않는 것이 이 서비스의 가장 중요한 규칙이다.
 * "3면 남음"을 보고 갔는데 없더라는 불만이, "2면 남음 + 1면 확인 필요"보다
 * 훨씬 크다. 숫자는 적게, 사실은 그대로 보여 준다.</p>
 */
@Service
public class CongestionService {

    private final SlotStatusRepository statusRepository;
    private final ParkingFloorRepository floorRepository;
    private final FloorCongestionSnapRepository snapRepository;

    public CongestionService(SlotStatusRepository statusRepository,
                             ParkingFloorRepository floorRepository,
                             FloorCongestionSnapRepository snapRepository) {
        this.statusRepository = statusRepository;
        this.floorRepository = floorRepository;
        this.snapRepository = snapRepository;
    }

    /** 층별 잔여 공간과 혼잡도 등급. 안내 화면의 본문이다. */
    @Transactional(readOnly = true)
    public List<FloorCongestionResponse> byFloor(Long lotId) {
        Map<Integer, String> labels = new LinkedHashMap<>();
        for (ParkingFloor floor : floorRepository.findByLotIdOrderByFloorNo(lotId)) {
            labels.put(floor.getFloorNo(), floor.getFloorLabel());
        }

        List<FloorCongestionResponse> result = new ArrayList<>();
        for (SlotStatusRepository.FloorCount row : statusRepository.countByFloor(lotId)) {
            long total = row.getTotal();
            double rate = total == 0 ? 0.0 : (double) row.getOccupiedCount() / total;
            FloorCongestionSnap.Level level = FloorCongestionSnap.Level.of(rate);
            result.add(new FloorCongestionResponse(
                    row.getFloorNo(),
                    labels.getOrDefault(row.getFloorNo(), "B" + row.getFloorNo()),
                    (int) total,
                    (int) row.getFreeCount(),
                    (int) row.getOccupiedCount(),
                    (int) row.getUncertainCount(),
                    Math.round(rate * 10000) / 10000.0,
                    level.name(),
                    level.label()));
        }
        return result;
    }

    /**
     * 주차장 전체 요약. 대시보드 맨 위의 큰 숫자 넉 줄이 이 값이다.
     *
     * <p>층별 결과를 다시 합쳐서 구한다. 전체를 따로 세는 질의를 하나 더
     * 만들면 두 숫자가 어긋나는 날이 반드시 온다. 하나를 다른 하나에서
     * 유도하면 어긋날 수가 없다.</p>
     */
    @Transactional(readOnly = true)
    public LotSummaryResponse summary(Long lotId) {
        List<FloorCongestionResponse> floors = byFloor(lotId);
        int total = floors.stream().mapToInt(FloorCongestionResponse::total).sum();
        int free = floors.stream().mapToInt(FloorCongestionResponse::free).sum();
        int occupied = floors.stream()
                .mapToInt(FloorCongestionResponse::occupied).sum();
        int uncertain = floors.stream()
                .mapToInt(FloorCongestionResponse::uncertain).sum();
        double rate = total == 0 ? 0.0 : (double) occupied / total;
        FloorCongestionSnap.Level level = FloorCongestionSnap.Level.of(rate);

        List<TypeAvailabilityResponse> byType = new ArrayList<>();
        for (SlotStatusRepository.TypeCount row : statusRepository.countByType(lotId)) {
            SlotType type = row.getSlotType();
            byType.add(new TypeAvailabilityResponse(type.name(), type.label(),
                    (int) row.getTotal(), (int) row.getFreeCount()));
        }

        return new LotSummaryResponse(lotId, total, free, occupied, uncertain,
                Math.round(rate * 10000) / 10000.0, level.name(),
                level.label(), floors, byType, OffsetDateTime.now());
    }

    /**
     * 지금 상태를 눈금으로 찍어 둔다. 10분마다 스케줄러가 부른다.
     *
     * <p>이용자가 정말 알고 싶은 것은 "지금 혼잡한가"가 아니라 "평소 이 시간엔
     * 어떤가"다. 지금 만차여도 20분 뒤면 빠진다는 것을 알면 기다린다.</p>
     */
    @Transactional
    public int snapshot(Long lotId, OffsetDateTime at) {
        int saved = 0;
        for (FloorCongestionResponse floor : byFloor(lotId)) {
            snapRepository.save(new FloorCongestionSnap(
                    lotId, floor.floorNo(), at, floor.total(),
                    floor.occupied(), floor.uncertain()));
            saved++;
        }
        return saved;
    }

    /** 층 하나의 하루 추이. 시간대별 차트의 원본이다. */
    @Transactional(readOnly = true)
    public List<FloorCongestionSnap> trend(Long lotId, int floorNo,
                                           OffsetDateTime from,
                                           OffsetDateTime to) {
        return snapRepository
                .findByLotIdAndFloorNoAndCapturedAtBetweenOrderByCapturedAt(
                        lotId, floorNo, from, to);
    }
}
