package com.visionai.parking.domain.parking.session;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.parking.fee.FeeBreakdown;
import com.visionai.parking.domain.parking.lot.ParkingLot;
import com.visionai.parking.domain.vehicle.PlateNumbers;
import com.visionai.parking.domain.vehicle.Vehicle;

/**
 * 주차 세션. 입차 한 번부터 출차·정산까지를 한 건으로 묶는다.
 *
 * <p>이 엔티티의 설계에서 가장 중요한 점은 <b>상태를 바꾸는 통로를 좁혀
 * 두었다</b>는 것이다. setter 를 열어 두면 서비스 어디에서나 exit_at 만 넣고
 * status 는 그대로 두는 식의 반쪽 변경이 생긴다. 그런 행이 하나만 있어도
 * 미정산 집계가 영원히 맞지 않는다. 그래서 출차는 {@link #close} 하나로만
 * 가능하게 했다.</p>
 */
@Entity
@Table(name = "parking_session")
public class ParkingSession extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "session_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id", nullable = false)
    private ParkingLot lot;

    @Column(name = "plate_number", nullable = false, length = 20)
    private String plateNumber;

    /** 미등록 차량도 입차할 수 있으므로 null 을 허용한다. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id")
    private Vehicle vehicle;

    @Column(name = "entry_at", nullable = false)
    private OffsetDateTime entryAt;

    @Column(name = "exit_at")
    private OffsetDateTime exitAt;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "status", nullable = false, columnDefinition = "session_status")
    private SessionStatus status = SessionStatus.OPEN;

    @Column(name = "parked_minutes")
    private Integer parkedMinutes;

    @Column(name = "gross_amount", nullable = false)
    private int grossAmount;

    @Column(name = "discount_amount", nullable = false)
    private int discountAmount;

    @Column(name = "final_amount", nullable = false)
    private int finalAmount;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "payment_status", nullable = false,
            columnDefinition = "payment_status")
    private PaymentStatus paymentStatus = PaymentStatus.UNPAID;

    @Column(name = "pass_id")
    private Long passId;

    @Column(name = "entry_log_id")
    private Long entryLogId;

    @Column(name = "exit_log_id")
    private Long exitLogId;

    /** 관리자가 차량번호를 손으로 고쳤는지 여부. 정산 분쟁에서 근거가 된다. */
    @Column(name = "plate_corrected", nullable = false)
    private boolean plateCorrected;

    @Column(name = "memo", length = 200)
    private String memo;

    protected ParkingSession() {
    }

    /** 입차 세션을 연다. 차량번호는 저장 직전에 한 번 더 정규화한다. */
    public static ParkingSession open(ParkingLot lot, String plateNumber,
                                      Vehicle vehicle, OffsetDateTime entryAt,
                                      Long entryLogId) {
        ParkingSession session = new ParkingSession();
        session.lot = lot;
        session.plateNumber = PlateNumbers.normalize(plateNumber);
        session.vehicle = vehicle;
        session.entryAt = entryAt;
        session.entryLogId = entryLogId;
        session.status = SessionStatus.OPEN;
        session.paymentStatus = PaymentStatus.UNPAID;
        return session;
    }

    /**
     * 출차 처리와 금액 반영을 한 번에 끝낸다.
     *
     * <p>계산 결과를 통째로 받는 이유는, 금액 항목끼리 서로 어긋나지 않게
     * 하기 위해서다. 총액만 따로 넣고 할인액은 나중에 넣는 식이면 그 사이에
     * 조회한 화면이 잘못된 금액을 보여 준다.</p>
     */
    public void close(OffsetDateTime exitAt, FeeBreakdown breakdown,
                      Long exitLogId, Long passId) {
        if (status != SessionStatus.OPEN) {
            throw new IllegalStateException("열린 세션만 출차 처리할 수 있다.");
        }
        if (exitAt.isBefore(entryAt)) {
            throw new IllegalArgumentException("출차 시각이 입차 시각보다 빠르다.");
        }
        this.exitAt = exitAt;
        this.exitLogId = exitLogId;
        this.passId = passId;
        this.parkedMinutes = (int) breakdown.parkedMinutes();
        this.grossAmount = (int) breakdown.grossAmount();
        this.discountAmount = (int) breakdown.discountAmount();
        this.finalAmount = (int) breakdown.finalAmount();
        this.status = SessionStatus.CLOSED;
        // 금액이 0원이면 받을 것이 없다. 정기권 면제와 할인으로 0원이 된
        // 경우를 구분해 두면 매출 집계에서 정기권 이용 건수를 따로 셀 수 있다.
        if (breakdown.exempt()) {
            this.paymentStatus = PaymentStatus.EXEMPTED;
        } else if (this.finalAmount == 0) {
            this.paymentStatus = PaymentStatus.PAID;
        } else {
            this.paymentStatus = PaymentStatus.UNPAID;
        }
    }

    /** 수납이 끝났음을 기록한다. */
    public void markPaid() {
        if (paymentStatus == PaymentStatus.PAID
                || paymentStatus == PaymentStatus.EXEMPTED) {
            throw new IllegalStateException("이미 정산이 끝난 건이다.");
        }
        this.paymentStatus = PaymentStatus.PAID;
    }

    /**
     * 차량번호를 고친다. AI 가 잘못 읽은 번호를 요원이 바로잡는 통로다.
     *
     * <p>고친 사실을 {@code plateCorrected} 로 남긴다. 나중에 "이 번호는 누가
     * 정했나"를 물을 때, 자동 인식 결과인지 사람이 고친 값인지 구분할 수
     * 있어야 한다.</p>
     */
    public void correctPlateNumber(String plateNumber, String reason) {
        String normalized = PlateNumbers.normalize(plateNumber);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("빈 차량번호로 고칠 수 없다.");
        }
        this.plateNumber = normalized;
        this.plateCorrected = true;
        this.memo = reason;
    }

    public void cancel(String reason) {
        this.status = SessionStatus.CANCELLED;
        this.memo = reason;
    }

    public void linkVehicle(Vehicle vehicle) {
        this.vehicle = vehicle;
    }

    public boolean isOpen() {
        return status == SessionStatus.OPEN;
    }

    public boolean isUnpaid() {
        return status == SessionStatus.CLOSED
                && paymentStatus == PaymentStatus.UNPAID;
    }

    public Long getId() {
        return id;
    }

    public ParkingLot getLot() {
        return lot;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public OffsetDateTime getEntryAt() {
        return entryAt;
    }

    public OffsetDateTime getExitAt() {
        return exitAt;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public Integer getParkedMinutes() {
        return parkedMinutes;
    }

    public int getGrossAmount() {
        return grossAmount;
    }

    public int getDiscountAmount() {
        return discountAmount;
    }

    public int getFinalAmount() {
        return finalAmount;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public Long getPassId() {
        return passId;
    }

    public Long getEntryLogId() {
        return entryLogId;
    }

    public Long getExitLogId() {
        return exitLogId;
    }

    public boolean isPlateCorrected() {
        return plateCorrected;
    }

    public String getMemo() {
        return memo;
    }
}
