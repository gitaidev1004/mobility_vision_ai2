package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VisitReservationRepository
        extends JpaRepository<VisitReservation, Long>, VisitReservationSearch {

    List<VisitReservation> findByHouseholdIdOrderByVisitFromDesc(Long householdId);

    List<VisitReservation> findByStatusOrderByVisitFromAsc(VisitStatus status);

    /**
     * 같은 세대·같은 차량의 기간이 겹치는 살아 있는 예약을 찾는다.
     *
     * <p>겹침 조건은 {@code from < 상대 to AND to > 상대 from} 이다.
     * 경계가 맞닿는 경우(앞 예약의 종료와 뒤 예약의 시작이 같은 시각)는
     * 겹치지 않는 것으로 본다. 오전 손님이 나가는 시각에 오후 손님이
     * 들어오는 일정은 현실에서 흔하고, 그걸 막으면 민원이 된다.</p>
     *
     * <p>이 질의와 07_database/01_create_tables.sql 의 배타 제약은 같은
     * 뜻을 두 군데에 적은 것이다. 한쪽을 고치면 다른 쪽도 고쳐야 한다.
     * PostgreSQL 의 {@code tstzrange(from, to)} 는 기본이 반열린 구간
     * {@code [from, to)} 이라 여기의 부등호와 똑같이 동작한다.</p>
     */
    @Query("select v from VisitReservation v "
            + "where v.householdId = :householdId "
            + "and v.plateNumber = :plateNumber "
            + "and v.status in ('REQUESTED', 'APPROVED') "
            + "and v.visitFrom < :to and v.visitTo > :from")
    List<VisitReservation> findOverlapping(@Param("householdId") Long householdId,
                                           @Param("plateNumber") String plateNumber,
                                           @Param("from") OffsetDateTime from,
                                           @Param("to") OffsetDateTime to);

    /** 입차 대조 대상이 되는, 지금 시각 언저리의 살아 있는 예약. */
    @Query("select v from VisitReservation v "
            + "where v.status in ('REQUESTED', 'APPROVED') "
            + "and v.visitFrom <= :until and v.visitTo >= :since")
    List<VisitReservation> findActiveAround(@Param("since") OffsetDateTime since,
                                            @Param("until") OffsetDateTime until);

    /** 허용 시간이 지나도록 들어오지 않은 예약. 야간 배치가 쓴다. */
    @Query("select v from VisitReservation v "
            + "where v.status in ('REQUESTED', 'APPROVED') and v.visitTo < :before")
    List<VisitReservation> findStale(@Param("before") OffsetDateTime before);

    /** 세대별 이번 달 예약 건수. 세대 할당량 검사에 쓴다. */
    @Query("select count(v) from VisitReservation v "
            + "where v.householdId = :householdId and v.visitFrom >= :from "
            + "and v.status <> 'CANCELLED'")
    long countThisMonth(@Param("householdId") Long householdId,
                        @Param("from") OffsetDateTime from);
}
