package com.visionai.parking.domain.parking.payment;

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

import com.visionai.parking.domain.parking.session.ParkingSession;
import com.visionai.parking.domain.parking.session.PaymentStatus;
import com.visionai.parking.domain.user.AppUser;

/**
 * 결제 내역 한 건.
 *
 * <p>세션에 결제 상태를 두고도 결제 테이블을 따로 만든 이유가 있다. 세션의
 * {@code paymentStatus} 는 '지금 상태'만 알려 준다. 카드가 두 번 거절된 뒤
 * 현금으로 받았다면 그 과정 전체가 기록으로 남아야 한다. 실패 기록은 여러
 * 건 쌓일 수 있고, 성공한 결제만 한 건으로 제한된다.</p>
 */
@Entity
@Table(name = "payment")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "payment_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private ParkingSession session;

    @Column(name = "amount", nullable = false)
    private int amount;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "method", nullable = false, columnDefinition = "payment_method")
    private PaymentMethod method;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "status", nullable = false, columnDefinition = "payment_status")
    private PaymentStatus status = PaymentStatus.PAID;

    /** 결제 대행사가 돌려준 승인 번호. 대사(對査)와 취소에 반드시 필요하다. */
    @Column(name = "approval_no", length = 40)
    private String approvalNo;

    @Column(name = "paid_at", nullable = false)
    private OffsetDateTime paidAt = OffsetDateTime.now();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "operator_id")
    private AppUser operator;

    @Column(name = "memo", length = 200)
    private String memo;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    protected Payment() {
    }

    public static Payment paid(ParkingSession session, int amount,
                               PaymentMethod method, String approvalNo,
                               AppUser operator, String memo) {
        Payment payment = new Payment();
        payment.session = session;
        payment.amount = amount;
        payment.method = method;
        payment.status = PaymentStatus.PAID;
        payment.approvalNo = approvalNo;
        payment.operator = operator;
        payment.memo = memo;
        payment.paidAt = OffsetDateTime.now();
        return payment;
    }

    /** 실패 기록도 남긴다. 어떤 수단이 왜 거절됐는지가 민원 대응의 근거다. */
    public static Payment failed(ParkingSession session, int amount,
                                 PaymentMethod method, String reason) {
        Payment payment = new Payment();
        payment.session = session;
        payment.amount = amount;
        payment.method = method;
        payment.status = PaymentStatus.FAILED;
        payment.memo = reason;
        payment.paidAt = OffsetDateTime.now();
        return payment;
    }

    public Long getId() {
        return id;
    }

    public ParkingSession getSession() {
        return session;
    }

    public int getAmount() {
        return amount;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getApprovalNo() {
        return approvalNo;
    }

    public OffsetDateTime getPaidAt() {
        return paidAt;
    }

    public AppUser getOperator() {
        return operator;
    }

    public String getMemo() {
        return memo;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
