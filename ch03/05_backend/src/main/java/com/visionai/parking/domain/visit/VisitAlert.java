package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;

import com.visionai.parking.common.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 관리사무소가 확인해야 할 알림 한 건.
 *
 * <p>알림을 예약 테이블의 플래그로 두지 않고 따로 뺀 이유가 있다. 미등록
 * 차량 알림에는 짝지을 예약이 아예 없다. 예약 테이블에 매달면 '예약 없는
 * 예약 행'을 만들어야 하고, 그 순간 예약 통계가 전부 틀어진다.</p>
 */
@Entity
@Table(name = "visit_alert")
public class VisitAlert extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "alert_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "alert_type", nullable = false, length = 20)
    private AlertType alertType;

    @Column(name = "gate_code", nullable = false, length = 20)
    private String gateCode;

    @Column(name = "plate_number", length = 20)
    private String plateNumber;

    /** 짝지을 예약이 있으면 채운다. 미등록 차량이면 null */
    @Column(name = "visit_id")
    private Long visitId;

    @Column(name = "detect_confidence")
    private Double detectConfidence;

    @Column(name = "ocr_confidence")
    private Double ocrConfidence;

    @Column(name = "message", nullable = false, length = 200)
    private String message;

    /** 관리자가 고른 유사 후보 번호(쉼표 구분). 화면에서 바로 고르게 한다. */
    @Column(name = "candidates", length = 200)
    private String candidates;

    @Column(name = "resolved", nullable = false)
    private boolean resolved;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "resolve_note", length = 200)
    private String resolveNote;

    protected VisitAlert() {
    }

    public static VisitAlert of(AlertType type, String gateCode, String plateNumber,
                                Long visitId, String message,
                                Double detectConfidence, Double ocrConfidence,
                                String candidates) {
        VisitAlert alert = new VisitAlert();
        alert.alertType = type;
        alert.gateCode = gateCode;
        alert.plateNumber = plateNumber;
        alert.visitId = visitId;
        alert.message = message;
        alert.detectConfidence = detectConfidence;
        alert.ocrConfidence = ocrConfidence;
        alert.candidates = candidates;
        return alert;
    }

    /** 관리자가 확인 처리한다. */
    public void resolve(Long staffId, OffsetDateTime when, String note) {
        this.resolved = true;
        this.resolvedBy = staffId;
        this.resolvedAt = when;
        this.resolveNote = note;
    }

    public Long getId() {
        return id;
    }

    public AlertType getAlertType() {
        return alertType;
    }

    public String getGateCode() {
        return gateCode;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public Long getVisitId() {
        return visitId;
    }

    public Double getDetectConfidence() {
        return detectConfidence;
    }

    public Double getOcrConfidence() {
        return ocrConfidence;
    }

    public String getMessage() {
        return message;
    }

    public String getCandidates() {
        return candidates;
    }

    public boolean isResolved() {
        return resolved;
    }

    public Long getResolvedBy() {
        return resolvedBy;
    }

    public OffsetDateTime getResolvedAt() {
        return resolvedAt;
    }

    public String getResolveNote() {
        return resolveNote;
    }
}
