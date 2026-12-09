package com.visionai.parking.domain.recognition;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * AI 추론 서버가 돌려준 인식 결과 원본 기록.
 *
 * <p>업무 테이블과 분리해 둔다. 주차 세션은 '업무적으로 확정된 사실'이고,
 * 이 로그는 '그때 AI 가 무엇을 보았는가'라는 증거다. 요원이 번호를 고치면
 * 세션의 번호는 바뀌지만 로그는 그대로 남아야 한다. 둘을 한 테이블에 두면
 * 수정과 동시에 증거가 사라진다.</p>
 */
@Entity
@Table(name = "recognition_log")
public class RecognitionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "log_id")
    private Long id;

    @Column(name = "lot_id")
    private Long lotId;

    @Column(name = "plate_number", length = 20)
    private String plateNumber;

    /** OCR 원본 문자열. 정규화 전의 값이라 오인식 분석에 쓴다. */
    @Column(name = "raw_text", length = 50)
    private String rawText;

    @Column(name = "camera_id", nullable = false, length = 30)
    private String cameraId;

    @Column(name = "event_type", nullable = false, length = 10)
    private String eventType;

    @Column(name = "detect_confidence", nullable = false, precision = 5, scale = 4)
    private BigDecimal detectConfidence;

    @Column(name = "ocr_confidence", nullable = false, precision = 5, scale = 4)
    private BigDecimal ocrConfidence;

    @Column(name = "score", nullable = false, precision = 5, scale = 4)
    private BigDecimal score = BigDecimal.ZERO;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "decision", nullable = false, columnDefinition = "decision_code")
    private DecisionCode decision;

    @Column(name = "reason", length = 200)
    private String reason;

    @Column(name = "image_path", length = 300)
    private String imagePath;

    @Column(name = "elapsed_ms", precision = 8, scale = 2)
    private BigDecimal elapsedMs;

    @Column(name = "session_id")
    private Long sessionId;

    @Column(name = "recognized_at", nullable = false)
    private OffsetDateTime recognizedAt = OffsetDateTime.now();

    protected RecognitionLog() {
    }

    public static RecognitionLog of(Long lotId, String plateNumber, String rawText,
                                    String cameraId, String eventType,
                                    double detectConfidence, double ocrConfidence,
                                    double score, DecisionCode decision,
                                    String reason, String imagePath,
                                    double elapsedMs) {
        RecognitionLog log = new RecognitionLog();
        log.lotId = lotId;
        log.plateNumber = plateNumber;
        log.rawText = rawText;
        log.cameraId = cameraId;
        log.eventType = eventType;
        log.detectConfidence = BigDecimal.valueOf(detectConfidence);
        log.ocrConfidence = BigDecimal.valueOf(ocrConfidence);
        log.score = BigDecimal.valueOf(score);
        log.decision = decision;
        log.reason = reason;
        log.imagePath = imagePath;
        log.elapsedMs = BigDecimal.valueOf(elapsedMs);
        log.recognizedAt = OffsetDateTime.now();
        return log;
    }

    /** 이 인식이 어느 주차 세션으로 이어졌는지 연결한다. */
    public void linkSession(Long sessionId) {
        this.sessionId = sessionId;
    }

    public Long getId() {
        return id;
    }

    public Long getLotId() {
        return lotId;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public String getRawText() {
        return rawText;
    }

    public String getCameraId() {
        return cameraId;
    }

    public String getEventType() {
        return eventType;
    }

    public BigDecimal getDetectConfidence() {
        return detectConfidence;
    }

    public BigDecimal getOcrConfidence() {
        return ocrConfidence;
    }

    public BigDecimal getScore() {
        return score;
    }

    public DecisionCode getDecision() {
        return decision;
    }

    public String getReason() {
        return reason;
    }

    public String getImagePath() {
        return imagePath;
    }

    public BigDecimal getElapsedMs() {
        return elapsedMs;
    }

    public Long getSessionId() {
        return sessionId;
    }

    public OffsetDateTime getRecognizedAt() {
        return recognizedAt;
    }
}
