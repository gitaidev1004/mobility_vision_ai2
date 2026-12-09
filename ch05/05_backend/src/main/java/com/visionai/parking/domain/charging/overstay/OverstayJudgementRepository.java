package com.visionai.parking.domain.charging.overstay;

import com.visionai.parking.domain.charging.occupancy.OverstayVerdict;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface OverstayJudgementRepository
        extends JpaRepository<OverstayJudgement, Long> {

    Optional<OverstayJudgement> findFirstByChargerIdOrderByJudgedAtDesc(
            Long chargerId);

    Optional<OverstayJudgement> findFirstBySessionIdOrderByJudgedAtDesc(
            Long sessionId);

    List<OverstayJudgement> findBySessionIdOrderByJudgedAtAsc(Long sessionId);

    /**
     * 충전기마다 가장 최근 판정 한 건씩.
     *
     * <p>PostgreSQL 의 {@code DISTINCT ON} 을 JPQL 로는 쓸 수 없어 상관
     * 부질의로 적었다. 판정 이력이 수십만 행이 되면 네이티브 질의로
     * 바꾸는 편이 낫다. 그때까지는 읽기 쉬운 쪽을 유지한다.</p>
     */
    @Query("select j from OverstayJudgement j where j.judgedAt = "
            + "(select max(j2.judgedAt) from OverstayJudgement j2 "
            + " where j2.charger.id = j.charger.id) "
            + "order by j.charger.bayCode")
    List<OverstayJudgement> findLatestPerCharger();

    @Query("select j from OverstayJudgement j where j.verdict in :verdicts "
            + "and j.judgedAt >= :since order by j.judgedAt desc")
    List<OverstayJudgement> findRecentByVerdicts(
            @Param("verdicts") List<OverstayVerdict> verdicts,
            @Param("since") OffsetDateTime since);

    @Query("select j.verdict, count(j), coalesce(sum(j.feeAmount), 0) "
            + "from OverstayJudgement j where j.judgedAt between :from and :to "
            + "group by j.verdict")
    List<Object[]> summarize(@Param("from") OffsetDateTime from,
                             @Param("to") OffsetDateTime to);
}
