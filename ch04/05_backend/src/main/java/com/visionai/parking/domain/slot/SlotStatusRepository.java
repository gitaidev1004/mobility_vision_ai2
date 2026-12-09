package com.visionai.parking.domain.slot;

import com.visionai.parking.domain.occupancy.policy.SlotState;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 면 현재 상태 저장소. 잔여 공간 집계가 모두 여기를 지난다.
 *
 * <p>집계를 엔티티로 끌어와 자바에서 세지 않는다. 면이 3만 개인 운영사
 * 화면에서 3만 행을 영속성 컨텍스트에 올리면 그 자체로 수백 밀리초가 든다.
 * {@code count(*) FILTER} 로 DB 가 세게 하면 읽어 오는 것은 몇 행뿐이다.</p>
 */
public interface SlotStatusRepository extends JpaRepository<SlotStatus, Long> {

    List<SlotStatus> findByLotIdAndFloorNo(Long lotId, int floorNo);

    List<SlotStatus> findByZoneId(Long zoneId);

    Optional<SlotStatus> findBySlotId(Long slotId);

    /**
     * 층별 잔여 공간 집계.
     *
     * <p>{@code state = 'FREE'} 조건이 부분 인덱스 idx_slot_free 와 정확히
     * 같아야 인덱스를 탄다. 조건을 {@code state <> 'OCCUPIED'} 로 쓰면
     * 보류까지 들어와 인덱스를 못 쓰고, 안내 숫자도 틀린다.</p>
     */
    @Query("""
            select s.floorNo as floorNo,
                   count(s) as total,
                   sum(case when s.state = com.visionai.parking.domain.occupancy.policy.SlotState.FREE
                            then 1 else 0 end) as freeCount,
                   sum(case when s.state = com.visionai.parking.domain.occupancy.policy.SlotState.OCCUPIED
                            then 1 else 0 end) as occupiedCount,
                   sum(case when s.state = com.visionai.parking.domain.occupancy.policy.SlotState.UNCERTAIN
                            then 1 else 0 end) as uncertainCount
              from SlotStatus s
             where s.lotId = :lotId
             group by s.floorNo
             order by s.floorNo
            """)
    List<FloorCount> countByFloor(@Param("lotId") Long lotId);

    /** 종류별 잔여 공간. 장애인·전기차 면은 따로 세야 한다. */
    @Query("""
            select s.slotType as slotType,
                   count(s) as total,
                   sum(case when s.state = com.visionai.parking.domain.occupancy.policy.SlotState.FREE
                            then 1 else 0 end) as freeCount
              from SlotStatus s
             where s.lotId = :lotId
             group by s.slotType
            """)
    List<TypeCount> countByType(@Param("lotId") Long lotId);

    long countByLotIdAndState(Long lotId, SlotState state);

    /** 점유인데 번호를 못 읽은 면. 불일치 원인을 좁힐 때 본다. */
    @Query("""
            select s from SlotStatus s
             where s.lotId = :lotId
               and s.state = com.visionai.parking.domain.occupancy.policy.SlotState.OCCUPIED
               and s.plateNumber is null
            """)
    List<SlotStatus> findOccupiedWithoutPlate(@Param("lotId") Long lotId);

    /** 층별 집계 결과를 담는 프로젝션. */
    interface FloorCount {
        int getFloorNo();

        long getTotal();

        long getFreeCount();

        long getOccupiedCount();

        long getUncertainCount();
    }

    /** 종류별 집계 결과를 담는 프로젝션. */
    interface TypeCount {
        SlotType getSlotType();

        long getTotal();

        long getFreeCount();
    }
}
