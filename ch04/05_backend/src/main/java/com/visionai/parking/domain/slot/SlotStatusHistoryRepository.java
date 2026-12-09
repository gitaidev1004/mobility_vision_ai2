package com.visionai.parking.domain.slot;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 상태 변경 이력 저장소. 민원 대응과 깜박임 측정에 쓴다. */
public interface SlotStatusHistoryRepository
        extends JpaRepository<SlotStatusHistory, Long> {

    List<SlotStatusHistory> findBySlotIdOrderByChangedAtDesc(Long slotId,
                                                             Pageable pageable);

    List<SlotStatusHistory> findByChangedAtBetweenOrderByChangedAtDesc(
            OffsetDateTime from, OffsetDateTime to, Pageable pageable);

    /**
     * 짧은 시간에 상태가 자주 뒤집힌 면.
     *
     * <p>히스테리시스를 걸었는데도 깜박이는 면이 있다면 그 면만 문제가 있다는
     * 뜻이다. 기둥 그림자가 하필 그 면에 걸리거나, 옆 면 차가 선을 밟고
     * 서 있거나 한다. 면 단위로 찾아내야 손을 쓸 수 있다.</p>
     */
    @Query("""
            select h.slotId as slotId, count(h) as changes
              from SlotStatusHistory h
             where h.changedAt >= :from
             group by h.slotId
            having count(h) >= :threshold
             order by count(h) desc
            """)
    List<FlickerCount> findFlickeringSlots(@Param("from") OffsetDateTime from,
                                           @Param("threshold") long threshold);

    /** 면별 상태 변경 횟수 프로젝션. */
    interface FlickerCount {
        Long getSlotId();

        long getChanges();
    }
}
