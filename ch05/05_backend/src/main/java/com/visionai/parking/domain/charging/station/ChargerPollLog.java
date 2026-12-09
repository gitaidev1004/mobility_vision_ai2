package com.visionai.parking.domain.charging.station;

import jakarta.persistence.*;

import java.time.OffsetDateTime;

/**
 * 충전기 폴링 기록.
 *
 * <p>성공만 남기면 안 된다. 실패 기록이 없으면 "그 시각에 통신이
 * 끊겼었다"를 증명할 수 없고, UNKNOWN 판정의 근거가 사라진다. 이용자가
 * 과태료에 이의를 제기했을 때 내밀 수 있는 것이 이 표다.</p>
 */
@Entity
@Table(name = "charger_poll_log")
public class ChargerPollLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "poll_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "charger_id", nullable = false)
    private Charger charger;

    @Column(name = "polled_at", nullable = false)
    private OffsetDateTime polledAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private Outcome outcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "reported_state", length = 16)
    private ChargerState reportedState;

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @Column(name = "retry_count", nullable = false)
    private short retryCount;

    @Column(name = "error_detail", length = 200)
    private String errorDetail;

    protected ChargerPollLog() {
    }

    public static ChargerPollLog ok(Charger charger, OffsetDateTime at,
                                    ChargerState state, int latencyMs,
                                    int retries) {
        ChargerPollLog log = new ChargerPollLog();
        log.charger = charger;
        log.polledAt = at;
        log.outcome = Outcome.OK;
        log.reportedState = state;
        log.latencyMs = latencyMs;
        log.retryCount = (short) retries;
        return log;
    }

    public static ChargerPollLog failed(Charger charger, OffsetDateTime at,
                                        Outcome outcome, int retries,
                                        String detail) {
        ChargerPollLog log = new ChargerPollLog();
        log.charger = charger;
        log.polledAt = at;
        log.outcome = outcome;
        log.retryCount = (short) retries;
        log.errorDetail = detail == null ? null
                : detail.substring(0, Math.min(200, detail.length()));
        return log;
    }

    public Long id() {
        return id;
    }

    public Charger charger() {
        return charger;
    }

    public OffsetDateTime polledAt() {
        return polledAt;
    }

    public Outcome outcome() {
        return outcome;
    }

    public ChargerState reportedState() {
        return reportedState;
    }

    public Integer latencyMs() {
        return latencyMs;
    }

    public short retryCount() {
        return retryCount;
    }

    public String errorDetail() {
        return errorDetail;
    }

    /** 폴링 결과. TIMEOUT 과 REJECTED 를 나눈 이유는 재시도 여부가 다르기 때문이다. */
    public enum Outcome {
        OK, TIMEOUT, REJECTED, UNAVAILABLE
    }
}
