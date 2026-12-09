package com.visionai.parking.domain.charging.session;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 충전량 샘플 한 건.
 *
 * <p>세션에 적산값만 들고 있으면 "언제부터 전류가 0 이었나"를 알 수 없다.
 * 충전기가 FINISHING 보고를 빠뜨린 채 CHARGING 만 계속 올려 보내는 고장이
 * 실제로 있고, 그때 이 표가 있으면 전류가 멎은 시점을 역산해 종료 시각을
 * 손으로 맞출 수 있다. 보험으로 쌓는 데이터다.</p>
 */
@Entity
@Table(name = "session_meter",
       uniqueConstraints = @UniqueConstraint(name = "uk_meter_sample",
               columnNames = {"session_id", "sampled_at"}))
public class SessionMeter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "meter_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private ChargeSession session;

    @Column(name = "sampled_at", nullable = false)
    private OffsetDateTime sampledAt;

    @Column(name = "energy_wh", nullable = false)
    private int energyWh;

    @Column(name = "current_a", nullable = false, precision = 6, scale = 1)
    private BigDecimal currentA = BigDecimal.ZERO;

    @Column(name = "soc_percent")
    private Short socPercent;

    protected SessionMeter() {
    }

    public SessionMeter(ChargeSession session, OffsetDateTime sampledAt,
                        int energyWh, BigDecimal currentA, Short socPercent) {
        this.session = session;
        this.sampledAt = sampledAt;
        this.energyWh = Math.max(0, energyWh);
        this.currentA = currentA == null ? BigDecimal.ZERO : currentA;
        this.socPercent = socPercent;
    }

    /** 전류가 사실상 멎었는지. 0.5A 미만은 대기 전력으로 본다. */
    public boolean idle() {
        return currentA.compareTo(new BigDecimal("0.5")) < 0;
    }

    public Long id() {
        return id;
    }

    public ChargeSession session() {
        return session;
    }

    public OffsetDateTime sampledAt() {
        return sampledAt;
    }

    public int energyWh() {
        return energyWh;
    }

    public BigDecimal currentA() {
        return currentA;
    }

    public Short socPercent() {
        return socPercent;
    }
}
