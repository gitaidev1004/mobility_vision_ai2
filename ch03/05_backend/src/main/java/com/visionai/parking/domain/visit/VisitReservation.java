package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.Objects;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.visit.policy.WindowVerdict;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * 방문 차량 예약 한 건.
 *
 * <p>세대와 신청자를 연관 관계(@ManyToOne)가 아니라 식별자 컬럼으로 들고
 * 있다. 연관을 걸면 목록 한 번 조회할 때마다 세대와 사용자 테이블이
 * 따라붙고, 권한 검사에 필요한 것은 사실 세대 번호 하나뿐이다. 필요한
 * 화면에서만 따로 조회해 붙이는 쪽이 질의 수를 예측하기 쉽다.</p>
 *
 * <p>상태 전이는 전부 이 클래스의 메서드를 거친다. 서비스에서
 * {@code setStatus()} 로 아무 값이나 넣을 수 있으면, 반려된 예약이
 * 입차 처리되는 길이 열린다.</p>
 */
@Entity
@Table(name = "visit_reservation")
public class VisitReservation extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "visit_id")
    private Long id;

    /** 방문을 받는 세대 */
    @Column(name = "household_id", nullable = false)
    private Long householdId;

    /** 예약을 신청한 입주민 계정 */
    @Column(name = "requested_by", nullable = false)
    private Long requestedBy;

    /** 정규화된 방문 차량번호 */
    @Column(name = "plate_number", nullable = false, length = 20)
    private String plateNumber;

    @Column(name = "visitor_name", length = 50)
    private String visitorName;

    /** 방문 목적. 개인정보를 적게 받기 위해 선택 입력으로 둔다. */
    @Column(name = "purpose", length = 100)
    private String purpose;

    @Column(name = "visit_from", nullable = false)
    private OffsetDateTime visitFrom;

    @Column(name = "visit_to", nullable = false)
    private OffsetDateTime visitTo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private VisitStatus status = VisitStatus.REQUESTED;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;

    @Column(name = "reject_reason", length = 200)
    private String rejectReason;

    @Column(name = "entered_at")
    private OffsetDateTime enteredAt;

    @Column(name = "exited_at")
    private OffsetDateTime exitedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_verdict", length = 20)
    private WindowVerdict entryVerdict;

    /**
     * 낙관적 잠금 버전.
     *
     * <p>관리사무소 두 사람이 같은 예약을 동시에 열어 한 명은 승인,
     * 한 명은 반려를 누르는 상황이 실제로 있다. 버전 컬럼이 없으면
     * 나중에 저장한 쪽이 조용히 이긴다. 버전을 걸면 뒤에 저장한 쪽이
     * 실패하고, 화면에 "다른 담당자가 먼저 처리했습니다"를 띄울 수 있다.</p>
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected VisitReservation() {
    }

    private VisitReservation(Long householdId, Long requestedBy, String plateNumber,
                             String visitorName, String purpose,
                             OffsetDateTime visitFrom, OffsetDateTime visitTo) {
        this.householdId = householdId;
        this.requestedBy = requestedBy;
        this.plateNumber = plateNumber;
        this.visitorName = visitorName;
        this.purpose = purpose;
        this.visitFrom = visitFrom;
        this.visitTo = visitTo;
        this.status = VisitStatus.REQUESTED;
    }

    /** 새 예약을 만든다. 시간 검증은 서비스가 정책 객체로 먼저 끝낸다. */
    public static VisitReservation request(Long householdId, Long requestedBy,
                                           String plateNumber, String visitorName,
                                           String purpose, OffsetDateTime visitFrom,
                                           OffsetDateTime visitTo) {
        return new VisitReservation(householdId, requestedBy, plateNumber,
                visitorName, purpose, visitFrom, visitTo);
    }

    // ------------------------------------------------------------ 상태 전이

    /** 관리사무소가 승인한다. */
    public void approve(Long staffId, OffsetDateTime when) {
        requireStatus(VisitStatus.REQUESTED);
        this.status = VisitStatus.APPROVED;
        this.approvedBy = staffId;
        this.approvedAt = when;
        this.rejectReason = null;
    }

    /** 관리사무소가 반려한다. 사유는 반드시 남긴다. */
    public void reject(Long staffId, OffsetDateTime when, String reason) {
        requireStatus(VisitStatus.REQUESTED);
        if (reason == null || reason.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST,
                    "반려 사유를 입력해야 합니다.");
        }
        this.status = VisitStatus.REJECTED;
        this.approvedBy = staffId;
        this.approvedAt = when;
        this.rejectReason = reason;
    }

    /** 입주민이 취소한다. 이미 들어온 차는 취소할 수 없다. */
    public void cancel() {
        if (status != VisitStatus.REQUESTED && status != VisitStatus.APPROVED) {
            throw new BusinessException(ErrorCode.VISIT_STATUS_CONFLICT,
                    "이미 " + status.label() + " 상태인 예약은 취소할 수 없습니다.");
        }
        this.status = VisitStatus.CANCELLED;
    }

    /** 입차를 기록한다. 판정 값도 함께 남겨 나중에 통계를 낼 수 있게 한다. */
    public void markEntered(OffsetDateTime when, WindowVerdict verdict) {
        if (!status.enterable()) {
            throw new BusinessException(ErrorCode.VISIT_STATUS_CONFLICT,
                    status.label() + " 상태에서는 입차 처리를 할 수 없습니다.");
        }
        this.enteredAt = when;
        this.entryVerdict = verdict;
        this.status = VisitStatus.ENTERED;
    }

    /** 출차를 기록한다. */
    public void markExited(OffsetDateTime when) {
        requireStatus(VisitStatus.ENTERED);
        this.exitedAt = when;
        this.status = VisitStatus.COMPLETED;
    }

    /** 허용 시간이 지나도록 들어오지 않은 예약을 닫는다. 야간 배치가 부른다. */
    public void expire() {
        if (status == VisitStatus.REQUESTED || status == VisitStatus.APPROVED) {
            this.status = VisitStatus.EXPIRED;
        }
    }

    /** 방문 시간만 바꾼다. 승인 뒤 시간을 고치면 승인은 취소된다. */
    public void reschedule(OffsetDateTime from, OffsetDateTime to) {
        if (status != VisitStatus.REQUESTED && status != VisitStatus.APPROVED) {
            throw new BusinessException(ErrorCode.VISIT_STATUS_CONFLICT,
                    status.label() + " 상태인 예약은 시간을 바꿀 수 없습니다.");
        }
        this.visitFrom = from;
        this.visitTo = to;
        // 시간이 바뀌면 승인 근거가 사라진다. 다시 승인을 받아야 한다.
        this.status = VisitStatus.REQUESTED;
        this.approvedBy = null;
        this.approvedAt = null;
    }

    private void requireStatus(VisitStatus expected) {
        if (status != expected) {
            throw new BusinessException(ErrorCode.VISIT_STATUS_CONFLICT,
                    expected.label() + " 상태에서만 할 수 있는 처리입니다. "
                            + "(현재 " + status.label() + ")");
        }
    }

    // ------------------------------------------------------------ 권한 판정

    /** 이 예약이 주어진 세대의 것인가. */
    public boolean belongsTo(Long otherHouseholdId) {
        return Objects.equals(householdId, otherHouseholdId);
    }

    /** 이 예약을 신청한 사람인가. */
    public boolean isRequestedBy(Long userId) {
        return Objects.equals(requestedBy, userId);
    }

    /** 입차 대조 대상으로 쓸 수 있는 살아 있는 예약인가. */
    public boolean isActive() {
        return status.active();
    }

    // ------------------------------------------------------------ 접근자

    public Long getId() {
        return id;
    }

    public Long getHouseholdId() {
        return householdId;
    }

    public Long getRequestedBy() {
        return requestedBy;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public String getVisitorName() {
        return visitorName;
    }

    public String getPurpose() {
        return purpose;
    }

    public OffsetDateTime getVisitFrom() {
        return visitFrom;
    }

    public OffsetDateTime getVisitTo() {
        return visitTo;
    }

    public VisitStatus getStatus() {
        return status;
    }

    public Long getApprovedBy() {
        return approvedBy;
    }

    public OffsetDateTime getApprovedAt() {
        return approvedAt;
    }

    public String getRejectReason() {
        return rejectReason;
    }

    public OffsetDateTime getEnteredAt() {
        return enteredAt;
    }

    public OffsetDateTime getExitedAt() {
        return exitedAt;
    }

    public WindowVerdict getEntryVerdict() {
        return entryVerdict;
    }

    public long getVersion() {
        return version;
    }
}
