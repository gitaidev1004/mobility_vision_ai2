package com.visionai.parking.domain.parking.pass;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 정기권 저장소. */
public interface SeasonPassRepository extends JpaRepository<SeasonPass, Long> {

    /**
     * 특정 날짜에 유효한 정기권을 찾는다. 출차 시 면제 판정에 쓴다.
     */
    @Query("""
            select p from SeasonPass p
            where p.lot.id = :lotId
              and p.plateNumber = :plateNumber
              and p.status = com.visionai.parking.domain.parking.pass.PassStatus.ACTIVE
              and p.startsOn <= :date and p.endsOn >= :date
            """)
    Optional<SeasonPass> findValidOn(@Param("lotId") Long lotId,
                                     @Param("plateNumber") String plateNumber,
                                     @Param("date") LocalDate date);

    /**
     * 기간이 겹치는 정기권이 있는지 본다.
     *
     * <p>DB 의 배타 제약이 최종 방어선이지만, 애플리케이션에서도 먼저 본다.
     * 제약 위반 예외는 "뭔가 충돌했다"는 것만 알려 줄 뿐 어느 정기권과
     * 겹쳤는지 화면에 보여 줄 수 없기 때문이다.</p>
     */
    @Query("""
            select p from SeasonPass p
            where p.lot.id = :lotId
              and p.plateNumber = :plateNumber
              and p.status = com.visionai.parking.domain.parking.pass.PassStatus.ACTIVE
              and p.startsOn <= :endsOn and p.endsOn >= :startsOn
              and (:excludeId is null or p.id <> :excludeId)
            """)
    List<SeasonPass> findOverlapping(@Param("lotId") Long lotId,
                                     @Param("plateNumber") String plateNumber,
                                     @Param("startsOn") LocalDate startsOn,
                                     @Param("endsOn") LocalDate endsOn,
                                     @Param("excludeId") Long excludeId);

    List<SeasonPass> findByLotIdOrderByEndsOnDesc(Long lotId);

    /** 만료 처리 대상. 일 1회 배치가 집어 간다. */
    @Query("""
            select p from SeasonPass p
            where p.status = com.visionai.parking.domain.parking.pass.PassStatus.ACTIVE
              and p.endsOn < :today
            """)
    List<SeasonPass> findExpirable(@Param("today") LocalDate today);
}
