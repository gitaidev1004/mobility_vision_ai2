package com.visionai.parking.domain.charging.overstay;

import com.visionai.parking.domain.charging.occupancy.OverstayDecision;
import com.visionai.parking.domain.charging.occupancy.OverstayRequest;
import com.visionai.parking.domain.charging.occupancy.OverstayVerdict;

import com.visionai.parking.domain.charging.session.ChargeSession;
import com.visionai.parking.domain.charging.station.Charger;
import jakarta.persistence.*;

import java.time.OffsetDateTime;

/**
 * 장기 점유 판정 이력 한 줄.
 *
 * <p>현재 판정만 세션에 들고 있으면 안 된다. 판정은 시간에 따라 바뀌고,
 * 민원이 들어오면 "그 시각에는 어떤 판정이었는가"를 답해야 한다. 특히
 * 통신 장애로 CANDIDATE 가 UNKNOWN 으로 내려갔다가 다시 올라온 구간은,
 * 이력이 없으면 설명할 방법이 없다.</p>
 *
 * <p>이 엔티티는 한 번 쓰면 고치지 않는다. 수정자(setter)가 하나도 없는
 * 것이 의도다. 판정이 바뀌면 새 행을 쌓는다.</p>
 */
@Entity
@Table(name = "overstay_judgement")
public class OverstayJudgement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "judgement_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private ChargeSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "charger_id", nullable = false)
    private Charger charger;

    @Column(name = "judged_at", nullable = false)
    private OffsetDateTime judgedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private OverstayVerdict verdict;

    @Column(name = "charge_ended_at")
    private OffsetDateTime chargeEndedAt;

    @Column(name = "last_seen_at")
    private OffsetDateTime lastSeenAt;

    @Column(name = "dwell_minutes", nullable = false)
    private int dwellMinutes;

    @Column(name = "grace_minutes", nullable = false)
    private int graceMinutes;

    @Column(name = "over_minutes", nullable = false)
    private int overMinutes;

    @Column(name = "data_gap_sec", nullable = false)
    private int dataGapSec;

    @Column(name = "fee_amount", nullable = false)
    private int feeAmount;

    @Column(nullable = false, length = 200)
    private String reason;

    protected OverstayJudgement() {
    }

    /** 판정 결과를 그대로 이력으로 옮긴다. */
    public OverstayJudgement(ChargeSession session, Charger charger,
                             OffsetDateTime judgedAt,
                             OverstayRequest request,
                             OverstayDecision decision) {
        this.session = session;
        this.charger = charger;
        this.judgedAt = judgedAt;
        this.verdict = decision.verdict();
        this.chargeEndedAt = request.chargeEndedAt();
        this.lastSeenAt = request.lastSeenAt();
        this.dwellMinutes = (int) Math.min(Integer.MAX_VALUE,
                decision.dwellMinutes());
        this.graceMinutes = decision.graceMinutes();
        this.overMinutes = (int) Math.min(Integer.MAX_VALUE,
                decision.overMinutes());
        this.dataGapSec = request.dataGapSeconds();
        this.feeAmount = decision.feeAmount();
        this.reason = truncate(decision.reason());
    }

    /** DB 컬럼이 200자이므로 넘치면 자른다. 사유 때문에 저장이 실패하면 안 된다. */
    private static String truncate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= 200 ? text : text.substring(0, 200);
    }

    public Long id() {
        return id;
    }

    public ChargeSession session() {
        return session;
    }

    public Charger charger() {
        return charger;
    }

    public OffsetDateTime judgedAt() {
        return judgedAt;
    }

    public OverstayVerdict verdict() {
        return verdict;
    }

    public OffsetDateTime chargeEndedAt() {
        return chargeEndedAt;
    }

    public OffsetDateTime lastSeenAt() {
        return lastSeenAt;
    }

    public int dwellMinutes() {
        return dwellMinutes;
    }

    public int graceMinutes() {
        return graceMinutes;
    }

    public int overMinutes() {
        return overMinutes;
    }

    public int dataGapSec() {
        return dataGapSec;
    }

    public int feeAmount() {
        return feeAmount;
    }

    public String reason() {
        return reason;
    }
}
