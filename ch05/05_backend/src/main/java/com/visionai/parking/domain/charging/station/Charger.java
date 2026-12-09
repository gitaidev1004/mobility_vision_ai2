package com.visionai.parking.domain.charging.station;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.charging.occupancy.ChargerKind;
import com.visionai.parking.domain.charging.support.ChargingErrorCode;
import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.CommonErrorCode;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * 충전기 한 대. 이 교재에서는 충전 구역 한 면과 일대일이다.
 *
 * <p>{@code lastOkAt} 이 이 엔티티에서 가장 중요한 컬럼이다. 충전기가
 * 지금 무슨 상태인지보다, 그 상태를 언제 들었는지가 장기 점유 판정을
 * 가른다. 30분 전에 들은 CHARGING 은 지금의 CHARGING 이 아니다.</p>
 */
@Entity
@Table(name = "charger",
       uniqueConstraints = @UniqueConstraint(name = "uk_charger_bay",
               columnNames = {"station_id", "bay_code"}))
public class Charger extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "charger_id")
    private Long id;

    @Column(name = "charger_code", nullable = false, unique = true, length = 20)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "station_id", nullable = false)
    private ChargingStation station;

    @Column(name = "bay_code", nullable = false, length = 10)
    private String bayCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ChargerKind kind;

    @Column(name = "power_kw", nullable = false, precision = 6, scale = 1)
    private BigDecimal powerKw;

    @Column(nullable = false, length = 20)
    private String connector;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ChargerState state = ChargerState.AVAILABLE;

    @Column(name = "state_changed_at", nullable = false)
    private OffsetDateTime stateChangedAt = OffsetDateTime.now();

    @Column(name = "last_ok_at")
    private OffsetDateTime lastOkAt;

    protected Charger() {
    }

    public Charger(String code, ChargingStation station, String bayCode,
                   ChargerKind kind, BigDecimal powerKw, String connector) {
        this.code = code;
        this.station = station;
        this.bayCode = bayCode;
        this.kind = kind;
        this.powerKw = powerKw;
        this.connector = connector;
    }

    /**
     * 충전기가 보고한 상태를 반영한다.
     *
     * <p>전이표에 없는 보고는 받지 않고 예외를 던진다. 그대로 받으면
     * 충전 시작 시각이 빈 완료 세션이 생겨 체류 시간을 계산할 수 없게
     * 된다. 다만 FAULTED 는 어느 상태에서든 올 수 있으므로 전이표가
     * 허용한다.</p>
     */
    public void applyReportedState(ChargerState reported, OffsetDateTime at) {
        if (reported == null) {
            throw new BusinessException(CommonErrorCode.INVALID_REQUEST,
                    "충전기 상태가 비어 있습니다.");
        }
        if (!state.canMoveTo(reported)) {
            throw new IllegalChargerTransition(code, state, reported);
        }
        if (reported != state) {
            this.state = reported;
            this.stateChangedAt = at;
        }
        this.lastOkAt = at;
    }

    /** 응답을 받지 못했을 때. 상태는 건드리지 않고 시각만 그대로 둔다. */
    public void markUnreachable() {
        // lastOkAt 를 일부러 갱신하지 않는다. 이 값이 멈춰 있어야
        // 데이터 누락 시간이 쌓이고, 임계를 넘으면 UNKNOWN 판정이 된다.
    }

    /** 마지막 정상 응답 이후 흐른 시간(초). 한 번도 못 받았으면 큰 값. */
    public long dataGapSeconds(OffsetDateTime now) {
        if (lastOkAt == null) {
            return Long.MAX_VALUE / 2;
        }
        return Math.max(0L, Duration.between(lastOkAt, now).getSeconds());
    }

    public boolean stale(OffsetDateTime now, int limitSeconds) {
        return dataGapSeconds(now) > limitSeconds;
    }

    public Long id() {
        return id;
    }

    public String code() {
        return code;
    }

    public ChargingStation station() {
        return station;
    }

    public String bayCode() {
        return bayCode;
    }

    public ChargerKind kind() {
        return kind;
    }

    public BigDecimal powerKw() {
        return powerKw;
    }

    public String connector() {
        return connector;
    }

    public ChargerState state() {
        return state;
    }

    public OffsetDateTime stateChangedAt() {
        return stateChangedAt;
    }

    public OffsetDateTime lastOkAt() {
        return lastOkAt;
    }

    /**
     * 전이표를 어긴 보고를 알리는 예외.
     *
     * <p>{@code ChargingErrorCode} 를 그대로 넘긴다. 공통 enum 을 인터페이스로
     * 바꿔 둔 덕분에 5장 고유 코드를 공통 예외에 실어 보낼 수 있다.</p>
     */
    public static class IllegalChargerTransition extends BusinessException {
        public IllegalChargerTransition(String code, ChargerState from,
                                        ChargerState to) {
            super(ChargingErrorCode.ILLEGAL_STATE_TRANSITION,
                    String.format("%s: %s → %s 전이는 허용되지 않습니다.",
                            code, from, to));
        }
    }
}
