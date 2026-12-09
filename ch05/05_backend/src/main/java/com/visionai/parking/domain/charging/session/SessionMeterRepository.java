package com.visionai.parking.domain.charging.session;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface SessionMeterRepository extends JpaRepository<SessionMeter, Long> {

    List<SessionMeter> findBySessionIdOrderBySampledAtDesc(Long sessionId);

    Optional<SessionMeter> findFirstBySessionIdOrderBySampledAtDesc(Long sessionId);

    /**
     * 전류가 마지막으로 흐른 시각.
     *
     * <p>충전기가 종료 보고를 빠뜨렸을 때 종료 시각을 역산하는 근거다.
     * 0.5A 를 기준으로 삼은 것은 대기 전력과 실제 충전을 가르기 위해서다.</p>
     */
    @Query("select max(m.sampledAt) from SessionMeter m "
            + "where m.session.id = :sessionId and m.currentA >= 0.5")
    Optional<OffsetDateTime> findLastEnergizedAt(
            @Param("sessionId") Long sessionId);
}
