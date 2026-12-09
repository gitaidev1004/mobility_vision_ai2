package com.visionai.parking.domain.rental.verify;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.rental.contract.RentalContract;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.match.MatchVerdict;
import com.visionai.parking.domain.rental.match.PlateMatchResult;

/**
 * 차량번호 확인 요청.
 *
 * <p>이 테이블이 이 장의 핵심이다. 자동으로 판단할 수 없는 건을 사람에게
 * 넘기는 통로이고, 동시에 "사람이 무엇을 보고 어떻게 결정했는지"를 남기는
 * 기록이다. 확인 요청 없이 담당자가 그냥 통과시키게 두면, 사고가 났을 때
 * 아무것도 남지 않는다.</p>
 */
@Entity
@Table(name = "plate_verification")
public class PlateVerification extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false)
    private RentalContract contract;

    @Enumerated(EnumType.STRING)
    @Column(name = "handover_type", nullable = false, length = 10)
    private HandoverType handoverType;

    @Column(name = "reserved_plate", nullable = false, length = 16)
    private String reservedPlate;

    @Column(name = "recognized_plate", nullable = false, length = 16)
    private String recognizedPlate;

    @Column(name = "raw_text", length = 32)
    private String rawText;

    @Enumerated(EnumType.STRING)
    @Column(name = "verdict", nullable = false, length = 12)
    private MatchVerdict verdict;

    /** 어느 자리가 어떻게 달랐는지. 화면에 그대로 찍는다. */
    @Column(name = "diff_summary", nullable = false, length = 200)
    private String diffSummary;

    @Column(name = "detect_confidence", nullable = false)
    private double detectConfidence;

    @Column(name = "ocr_confidence", nullable = false)
    private double ocrConfidence;

    /** 현장 사진 경로. 실제 파일은 저장소에 있고 여기에는 경로만 둔다. */
    @Column(name = "image_path", length = 200)
    private String imagePath;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private VerificationStatus status = VerificationStatus.PENDING;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    @Column(name = "decided_by", length = 40)
    private String decidedBy;

    @Column(name = "decision_note", length = 300)
    private String decisionNote;

    protected PlateVerification() {
    }

    public PlateVerification(RentalContract contract, HandoverType handoverType,
                             PlateMatchResult match, String imagePath) {
        this.contract = contract;
        this.handoverType = handoverType;
        this.reservedPlate = match.reservedPlate();
        this.recognizedPlate = match.recognizedPlate();
        this.rawText = match.rawText();
        this.verdict = match.verdict();
        this.diffSummary = match.diffSummary();
        this.detectConfidence = match.detectConfidence();
        this.ocrConfidence = match.ocrConfidence();
        this.imagePath = imagePath;
    }

    /** 같은 차가 맞다고 확인한다. */
    public void approve(String operator, String note) {
        ensureOpen();
        this.status = VerificationStatus.APPROVED;
        this.decidedAt = OffsetDateTime.now();
        this.decidedBy = operator;
        this.decisionNote = note;
    }

    /** 다른 차로 확정한다. */
    public void reject(String operator, String note) {
        ensureOpen();
        this.status = VerificationStatus.REJECTED;
        this.decidedAt = OffsetDateTime.now();
        this.decidedBy = operator;
        this.decisionNote = note;
    }

    private void ensureOpen() {
        if (status.closed()) {
            throw new RentalRuleException("VERIFICATION_ALREADY_CLOSED",
                    "이미 " + status.label() + " 처리된 확인 요청이다");
        }
    }

    public Long getId() {
        return id;
    }

    public RentalContract getContract() {
        return contract;
    }

    public HandoverType getHandoverType() {
        return handoverType;
    }

    public String getReservedPlate() {
        return reservedPlate;
    }

    public String getRecognizedPlate() {
        return recognizedPlate;
    }

    public String getRawText() {
        return rawText;
    }

    public MatchVerdict getVerdict() {
        return verdict;
    }

    public String getDiffSummary() {
        return diffSummary;
    }

    public double getDetectConfidence() {
        return detectConfidence;
    }

    public double getOcrConfidence() {
        return ocrConfidence;
    }

    public String getImagePath() {
        return imagePath;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public OffsetDateTime getDecidedAt() {
        return decidedAt;
    }

    public String getDecidedBy() {
        return decidedBy;
    }

    public String getDecisionNote() {
        return decisionNote;
    }
}
