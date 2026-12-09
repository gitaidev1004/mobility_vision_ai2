package com.visionai.parking.domain.rental.handover;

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
import com.visionai.parking.domain.rental.contract.RentalContract;
import com.visionai.parking.domain.rental.match.MatchVerdict;
import com.visionai.parking.domain.rental.match.PlateMatchResult;

/**
 * 인수·반납 이벤트 한 건.
 *
 * <p>계약 테이블에도 인수 시각과 반납 시각이 있다. 그런데도 이벤트를 따로
 * 남기는 이유는, 그때 무엇을 보고 그렇게 판단했는지를 보존해야 하기 때문이다.
 * 나중에 "왜 이 차를 그냥 내줬느냐"는 질문이 들어왔을 때, 그때의 인식 번호와
 * 신뢰도가 남아 있지 않으면 아무도 답할 수 없다.</p>
 */
@Entity
@Table(name = "handover_event")
public class HandoverEvent extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false)
    private RentalContract contract;

    @Enumerated(EnumType.STRING)
    @Column(name = "handover_type", nullable = false, length = 10)
    private HandoverType handoverType;

    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;

    /** 그때 AI 가 읽은 번호. 정규화 전 원본도 함께 남긴다. */
    @Column(name = "recognized_plate", length = 16)
    private String recognizedPlate;

    @Column(name = "raw_text", length = 32)
    private String rawText;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_verdict", nullable = false, length = 12)
    private MatchVerdict matchVerdict;

    @Column(name = "detect_confidence", nullable = false)
    private double detectConfidence;

    @Column(name = "ocr_confidence", nullable = false)
    private double ocrConfidence;

    /** 자동으로 통과했는가, 사람이 확인했는가. */
    @Column(name = "manual_approved", nullable = false)
    private boolean manualApproved;

    @Column(name = "operator", nullable = false, length = 40)
    private String operator;

    @Column(name = "note", length = 300)
    private String note;

    protected HandoverEvent() {
    }

    public HandoverEvent(RentalContract contract, HandoverType handoverType,
                         OffsetDateTime occurredAt, PlateMatchResult match,
                         String operator, boolean manualApproved) {
        this.contract = contract;
        this.handoverType = handoverType;
        this.occurredAt = occurredAt;
        this.recognizedPlate = match.recognizedPlate();
        this.rawText = match.rawText();
        this.matchVerdict = match.verdict();
        this.detectConfidence = match.detectConfidence();
        this.ocrConfidence = match.ocrConfidence();
        this.operator = operator;
        this.manualApproved = manualApproved;
        this.note = match.reason();
    }

    /** 사진 저장 경로의 앞부분. {계약번호}/{PICKUP|RETURN} 까지다. */
    public String pathPrefix() {
        return contract.getContractNo() + "/" + handoverType.pathSegment();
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

    public OffsetDateTime getOccurredAt() {
        return occurredAt;
    }

    public String getRecognizedPlate() {
        return recognizedPlate;
    }

    public String getRawText() {
        return rawText;
    }

    public MatchVerdict getMatchVerdict() {
        return matchVerdict;
    }

    public double getDetectConfidence() {
        return detectConfidence;
    }

    public double getOcrConfidence() {
        return ocrConfidence;
    }

    public boolean isManualApproved() {
        return manualApproved;
    }

    public String getOperator() {
        return operator;
    }

    public String getNote() {
        return note;
    }
}
