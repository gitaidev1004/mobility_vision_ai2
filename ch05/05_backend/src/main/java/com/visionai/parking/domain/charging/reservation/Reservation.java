package com.visionai.parking.domain.charging.reservation;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.charging.ev.EvVehicle;
import com.visionai.parking.domain.charging.station.Charger;
import com.visionai.parking.domain.charging.support.ChargingErrorCode;
import jakarta.persistence.*;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * 충전 예약 한 건.
 *
 * <p>겹침 금지는 DB 의 배타 제약이 최종 방어선이다. 이 엔티티는 그보다
 * 앞에서 거르는 1차 방어이고, 둘 다 있어야 한다. 애플리케이션만으로는
 * 서버가 두 대가 되는 순간 막지 못하고, DB 만으로는 사용자에게 친절한
 * 메시지를 줄 수 없다.</p>
 */
@Entity
@Table(name = "reservation")
public class Reservation extends BaseTimeEntity {

    /** 예약 최대 길이. DB 의 ck_res_span 과 같은 값이어야 한다. */
    public static final Duration MAX_SPAN = Duration.ofHours(4);

    /** 도착 인정 여유. 예약 시작 15분 전부터 도착으로 본다. */
    public static final Duration ARRIVAL_WINDOW = Duration.ofMinutes(15);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "reservation_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "charger_id", nullable = false)
    private Charger charger;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private EvVehicle vehicle;

    @Column(name = "reserved_from", nullable = false)
    private OffsetDateTime reservedFrom;

    @Column(name = "reserved_to", nullable = false)
    private OffsetDateTime reservedTo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ReservationStatus status = ReservationStatus.RESERVED;

    @Column(name = "arrived_at")
    private OffsetDateTime arrivedAt;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @Column(name = "cancel_reason", length = 100)
    private String cancelReason;

    protected Reservation() {
    }

    public Reservation(Charger charger, EvVehicle vehicle,
                       OffsetDateTime from, OffsetDateTime to,
                       OffsetDateTime now) {
        if (!to.isAfter(from)) {
            throw new BusinessException(ChargingErrorCode.RESERVATION_IN_PAST,
                    "종료 시각이 시작 시각보다 빠릅니다.");
        }
        if (Duration.between(from, to).compareTo(MAX_SPAN) > 0) {
            throw new BusinessException(ChargingErrorCode.RESERVATION_TOO_LONG);
        }
        if (from.isBefore(now.minus(ARRIVAL_WINDOW))) {
            throw new BusinessException(ChargingErrorCode.RESERVATION_IN_PAST);
        }
        this.charger = charger;
        this.vehicle = vehicle;
        this.reservedFrom = from;
        this.reservedTo = to;
    }

    /** 두 예약의 시간이 겹치는지. DB 의 tstzrange && 와 같은 뜻이다. */
    public boolean overlaps(OffsetDateTime from, OffsetDateTime to) {
        return reservedFrom.isBefore(to) && from.isBefore(reservedTo);
    }

    public void confirm() {
        requireOpen();
        this.status = ReservationStatus.CONFIRMED;
    }

    /**
     * 도착 처리.
     *
     * <p>도착하면 상태를 ARRIVED 로 바꾼다. ARRIVED 는 충전기 시간을 묶지
     * 않는 상태다. 도착한 차는 이미 세션으로 관리되므로, 예약이 계속
     * 시간을 묶고 있으면 충전이 예정보다 길어졌을 때 다음 예약을 넣을
     * 수 없다.</p>
     */
    public void markArrived(OffsetDateTime at) {
        requireOpen();
        this.status = ReservationStatus.ARRIVED;
        this.arrivedAt = at;
    }

    public void cancel(OffsetDateTime at, String reason) {
        if (status.closed()) {
            throw new BusinessException(ChargingErrorCode.RESERVATION_NOT_FOUND,
                    "이미 종료된 예약입니다.");
        }
        this.status = ReservationStatus.CANCELLED;
        this.cancelledAt = at;
        this.cancelReason = reason;
    }

    /** 예약 시간이 지나도록 오지 않은 경우. 배치가 하루에 몇 번 돌며 표시한다. */
    public void markNoShow(OffsetDateTime at) {
        if (status.closed() || status == ReservationStatus.ARRIVED) {
            return;
        }
        this.status = ReservationStatus.NO_SHOW;
        this.cancelledAt = at;
        this.cancelReason = "예약 시간 내 미도착";
    }

    public boolean arrivalWindowOpen(OffsetDateTime now) {
        return !now.isBefore(reservedFrom.minus(ARRIVAL_WINDOW))
                && !now.isAfter(reservedTo);
    }

    private void requireOpen() {
        if (status.closed()) {
            throw new BusinessException(ChargingErrorCode.RESERVATION_NOT_FOUND,
                    "이미 종료된 예약입니다.");
        }
    }

    public Long id() {
        return id;
    }

    public Charger charger() {
        return charger;
    }

    public EvVehicle vehicle() {
        return vehicle;
    }

    public OffsetDateTime reservedFrom() {
        return reservedFrom;
    }

    public OffsetDateTime reservedTo() {
        return reservedTo;
    }

    public ReservationStatus status() {
        return status;
    }

    public OffsetDateTime arrivedAt() {
        return arrivedAt;
    }

    public String cancelReason() {
        return cancelReason;
    }
}
