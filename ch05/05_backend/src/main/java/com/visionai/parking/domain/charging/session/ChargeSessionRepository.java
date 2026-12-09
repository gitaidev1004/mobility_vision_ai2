package com.visionai.parking.domain.charging.session;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface ChargeSessionRepository
        extends JpaRepository<ChargeSession, Long> {

    Optional<ChargeSession> findByCode(String code);

    /**
     * 충전기에 열려 있는 세션.
     *
     * <p>DB 의 부분 유일 인덱스가 하나뿐임을 보장하므로 Optional 로 받는다.
     * 보장이 없으면 List 로 받아 여러 건을 처리해야 하는데, 그런 코드는
     * 있어야 할 자리를 흐린다.</p>
     */
    @Query("select s from ChargeSession s where s.charger.id = :chargerId "
            + "and s.status in (com.visionai.parking.domain.charging.session"
            + ".SessionStatus.PREPARING, com.visionai.parking.domain.charging"
            + ".session.SessionStatus.CHARGING, com.visionai.parking.domain"
            + ".charging.session.SessionStatus.FINISHING)")
    Optional<ChargeSession> findActiveByChargerId(
            @Param("chargerId") Long chargerId);

    /** 상태 불명 세션까지 포함해 찾는다. 복구 처리에 쓴다. */
    @Query("select s from ChargeSession s where s.charger.id = :chargerId "
            + "and s.status <> com.visionai.parking.domain.charging.session"
            + ".SessionStatus.CLOSED order by s.openedAt desc")
    List<ChargeSession> findOpenByChargerId(@Param("chargerId") Long chargerId);

    /**
     * 충전은 끝났는데 아직 커넥터가 꽂혀 있는 세션.
     *
     * <p>장기 점유 판정이 매 주기마다 훑는 집합이다. 인덱스
     * {@code ix_sess_ended} 가 바로 이 조건을 위해 걸려 있다.</p>
     */
    @Query("select s from ChargeSession s where s.endedAt is not null "
            + "and s.unpluggedAt is null "
            + "and s.status <> com.visionai.parking.domain.charging.session"
            + ".SessionStatus.CLOSED")
    List<ChargeSession> findFinishedButPlugged();

    Page<ChargeSession> findByChargerIdOrderByOpenedAtDesc(Long chargerId,
                                                           Pageable pageable);

    Page<ChargeSession> findByPlateNumberOrderByOpenedAtDesc(String plateNumber,
                                                             Pageable pageable);

    @Query("select s from ChargeSession s where s.openedAt between :from and :to "
            + "order by s.openedAt desc")
    List<ChargeSession> findBetween(@Param("from") OffsetDateTime from,
                                    @Param("to") OffsetDateTime to);
}
