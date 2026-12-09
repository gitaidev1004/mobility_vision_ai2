package com.visionai.parking.domain.event;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 입출차 기록 저장소. */
public interface EntryExitEventRepository
        extends JpaRepository<EntryExitEvent, Long> {

    Optional<EntryExitEvent> findFirstByLotIdAndPlateNumberOrderByEventAtDesc(
            Long lotId, String plateNumber);

    List<EntryExitEvent> findByLotIdAndEventAtBetweenOrderByEventAtDesc(
            Long lotId, OffsetDateTime from, OffsetDateTime to,
            Pageable pageable);

    /**
     * 입출차 기록으로 센 재차 대수.
     *
     * <p>면 상태로 센 값과 비교해 불일치를 찾는다(4.5 (8)). 두 값이 같아야
     * 정상이지만, 실제로는 거의 언제나 다르다. 그 차이를 없애려 들지 말고
     * 분류해 기록하는 것이 옳다.</p>
     */
    @Query("""
            select coalesce(sum(case when e.eventType
                          = com.visionai.parking.domain.event.EntryExitEvent$EventType.ENTRY
                     then 1 else -1 end), 0)
              from EntryExitEvent e
             where e.lotId = :lotId and e.eventAt < :asOf
            """)
    long countParkedAt(@Param("lotId") Long lotId,
                       @Param("asOf") OffsetDateTime asOf);

    /** 시간대별 입·출차 건수. 수요 분석의 원본이다. */
    @Query(value = """
            select extract(hour from event_at at time zone 'Asia/Seoul')::int
                     as hour_of_day,
                   count(*) filter (where event_type = 'ENTRY') as entry_count,
                   count(*) filter (where event_type = 'EXIT')  as exit_count
              from entry_exit_event
             where lot_id = :lotId
               and event_at >= :from and event_at < :to
             group by 1
             order by 1
            """, nativeQuery = true)
    List<HourlyCount> countByHour(@Param("lotId") Long lotId,
                                  @Param("from") OffsetDateTime from,
                                  @Param("to") OffsetDateTime to);

    /** 들어왔는데 아직 나가지 않았고 면도 못 찾은 차. */
    @Query("""
            select e from EntryExitEvent e
             where e.lotId = :lotId
               and e.eventType
                   = com.visionai.parking.domain.event.EntryExitEvent$EventType.ENTRY
               and e.matchedSlotId is null
               and e.eventAt < :asOf
               and not exists (
                     select 1 from EntryExitEvent x
                      where x.lotId = e.lotId
                        and x.plateNumber = e.plateNumber
                        and x.eventType
                            = com.visionai.parking.domain.event.EntryExitEvent$EventType.EXIT
                        and x.eventAt > e.eventAt)
             order by e.eventAt
            """)
    List<EntryExitEvent> findUnmatchedEntries(@Param("lotId") Long lotId,
                                              @Param("asOf") OffsetDateTime asOf,
                                              Pageable pageable);

    /** 시간대별 집계 프로젝션. */
    interface HourlyCount {
        int getHourOfDay();

        long getEntryCount();

        long getExitCount();
    }
}
