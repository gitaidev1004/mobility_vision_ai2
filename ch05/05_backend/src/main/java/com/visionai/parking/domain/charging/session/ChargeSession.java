package com.visionai.parking.domain.charging.session;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.charging.ev.EvVehicle;
import com.visionai.parking.domain.charging.reservation.Reservation;
import com.visionai.parking.domain.charging.station.Charger;
import com.visionai.parking.domain.charging.support.ChargingErrorCode;
import jakarta.persistence.*;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * 충전 세션 한 건.
 *
 * <p>시각을 네 개나 들고 있다. 줄이고 싶은 유혹이 크지만 하나도 뺄 수 없다.</p>
 *
 * <ul>
 *   <li>{@code openedAt} — 세션을 연 시각. 업무 서버가 찍는다.</li>
 *   <li>{@code startedAt} — 전류가 흐르기 시작한 시각. 충전기가 알려 준다.</li>
 *   <li>{@code endedAt} — 전류가 멈춘 시각. 충전기가 알려 준다.</li>
 *   <li>{@code unpluggedAt} — 커넥터를 뽑은 시각. 충전기가 알려 준다.</li>
 * </ul>
 *
 * <p>{@code endedAt} 과 {@code unpluggedAt} 의 간격이 바로 장기 점유다.
 * 둘을 한 컬럼으로 합치면 이 장의 주제가 사라진다.</p>
 */
@Entity
@Table(name = "charge_session")
public class ChargeSession extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "session_id")
    private Long id;

    @Column(name = "session_code", nullable = false, unique = true, length = 30)
    private String code;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "charger_id", nullable = false)
    private Charger charger;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id")
    private EvVehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reservation_id")
    private Reservation reservation;

    @Column(name = "plate_number", length = 20)
    private String plateNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SessionStatus status = SessionStatus.PREPARING;

    @Column(name = "opened_at", nullable = false)
    private OffsetDateTime openedAt;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "ended_at")
    private OffsetDateTime endedAt;

    @Column(name = "unplugged_at")
    private OffsetDateTime unpluggedAt;

    @Column(name = "energy_wh", nullable = false)
    private int energyWh;

    @Column(name = "soc_percent")
    private Short socPercent;

    @Column(name = "end_reason", length = 20)
    private String endReason;

    protected ChargeSession() {
    }

    public ChargeSession(String code, Charger charger, EvVehicle vehicle,
                         Reservation reservation, String plateNumber,
                         OffsetDateTime openedAt) {
        this.code = code;
        this.charger = charger;
        this.vehicle = vehicle;
        this.reservation = reservation;
        this.plateNumber = plateNumber;
        this.openedAt = openedAt;
    }

    // ---------------------------------------------------------- 상태 변경
    /** 전류가 흐르기 시작했다. */
    public void start(OffsetDateTime at) {
        this.status = SessionStatus.CHARGING;
        this.startedAt = at;
    }

    /**
     * 전류가 멈췄다. 커넥터는 아직 꽂혀 있다.
     *
     * <p>이미 종료된 세션에 종료 보고가 또 들어와도 시각을 덮어쓰지
     * 않는다. 충전기가 재접속하면 마지막 이벤트를 다시 보내는 일이 흔한데,
     * 덮어쓰면 체류 시간이 매번 0분으로 돌아가 장기 점유를 영영 놓친다.</p>
     */
    public void finish(OffsetDateTime at, int energyWh, Short soc) {
        if (this.endedAt == null) {
            this.endedAt = at;
        }
        this.status = SessionStatus.FINISHING;
        this.energyWh = Math.max(this.energyWh, energyWh);
        if (soc != null) {
            this.socPercent = soc;
        }
    }

    /** 커넥터가 뽑혔다. 세션을 닫는다. */
    public void close(OffsetDateTime at, String reason) {
        if (status == SessionStatus.CLOSED) {
            throw new BusinessException(ChargingErrorCode.SESSION_ALREADY_CLOSED);
        }
        if (this.endedAt == null) {
            // 전류 차단 보고를 못 받고 분리만 받은 경우. 같은 시각으로 맞춘다.
            this.endedAt = at;
        }
        this.unpluggedAt = at;
        this.status = SessionStatus.CLOSED;
        this.endReason = reason;
    }

    /** 충전기 응답이 끊겨 상태를 알 수 없다. */
    public void markUnknown() {
        if (status.active()) {
            this.status = SessionStatus.UNKNOWN;
        }
    }

    public void markError(String reason) {
        this.status = SessionStatus.ERROR;
        this.endReason = reason;
    }

    public void updateMeter(int energyWh, Short soc) {
        // 적산값은 줄어들 수 없다. 줄어든 보고는 적산계 교체나 재부팅이다.
        this.energyWh = Math.max(this.energyWh, energyWh);
        if (soc != null) {
            this.socPercent = soc;
        }
    }

    // ---------------------------------------------------------- 계산
    /** 충전에 걸린 시간(분). 시작이나 종료가 없으면 비어 있다. */
    public Long chargingMinutes() {
        if (startedAt == null || endedAt == null) {
            return null;
        }
        return Duration.between(startedAt, endedAt).toMinutes();
    }

    /**
     * 충전 완료 후 머문 시간(분).
     *
     * <p>아직 커넥터가 꽂혀 있으면 {@code now} 까지로 센다. 뽑혔으면
     * 뽑은 시각까지다. 이 값이 허용 체류 시간을 넘으면 장기 점유다.</p>
     */
    public Long dwellMinutes(OffsetDateTime now) {
        if (endedAt == null) {
            return null;
        }
        OffsetDateTime until = unpluggedAt != null ? unpluggedAt : now;
        long minutes = Duration.between(endedAt, until).toMinutes();
        return Math.max(0L, minutes);
    }

    public boolean plugged() {
        return status.active() && unpluggedAt == null;
    }

    public Long id() {
        return id;
    }

    public String code() {
        return code;
    }

    public Charger charger() {
        return charger;
    }

    public EvVehicle vehicle() {
        return vehicle;
    }

    public Reservation reservation() {
        return reservation;
    }

    public String plateNumber() {
        return plateNumber;
    }

    public SessionStatus status() {
        return status;
    }

    public OffsetDateTime openedAt() {
        return openedAt;
    }

    public OffsetDateTime startedAt() {
        return startedAt;
    }

    public OffsetDateTime endedAt() {
        return endedAt;
    }

    public OffsetDateTime unpluggedAt() {
        return unpluggedAt;
    }

    public int energyWh() {
        return energyWh;
    }

    public Short socPercent() {
        return socPercent;
    }

    public String endReason() {
        return endReason;
    }
}
