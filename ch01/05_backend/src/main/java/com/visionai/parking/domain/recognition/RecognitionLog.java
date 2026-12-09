package com.visionai.parking.domain.recognition;

import java.math.BigDecimal;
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

import com.visionai.parking.domain.vehicle.Vehicle;

/**
 * AI 인식 결과 로그 엔티티. recognition_log 테이블과 매핑된다.
 *
 * <p>업무 데이터(차량, 주차 세션)와 분리해 두는 이유는 두 가지다.
 * 첫째, 오인식 분석을 하려면 '틀린 결과'도 남겨야 한다. 둘째, 로그는
 * 양이 많아 업무 테이블과 보관 주기가 다르다.</p>
 */
@Entity
@Table(name = "recognition_log")
public class RecognitionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "log_id")
    private Long id;

    @Column(name = "plate_number", length = 20)
    private String plateNumber;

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

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "decision", nullable = false, columnDefinition = "decision_code")
    private DecisionCode decision;

    @Column(name = "reason", length = 200)
    private String reason;

    @Column(name = "image_path", length = 300)
    private String imagePath;

    @Column(name = "elapsed_ms", precision = 8, scale = 2)
    private BigDecimal elapsedMs;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id")
    private Vehicle vehicle;

    @Column(name = "recognized_at", nullable = false)
    private OffsetDateTime recognizedAt;

    protected RecognitionLog() {
    }

    private RecognitionLog(Builder builder) {
        this.plateNumber = builder.plateNumber;
        this.rawText = builder.rawText;
        this.cameraId = builder.cameraId;
        this.eventType = builder.eventType;
        this.detectConfidence = scale(builder.detectConfidence);
        this.ocrConfidence = scale(builder.ocrConfidence);
        this.decision = builder.decision;
        this.reason = builder.reason;
        this.imagePath = builder.imagePath;
        this.elapsedMs = BigDecimal.valueOf(builder.elapsedMs)
                .setScale(2, java.math.RoundingMode.HALF_UP);
        this.vehicle = builder.vehicle;
        this.recognizedAt = builder.recognizedAt != null
                ? builder.recognizedAt : OffsetDateTime.now();
    }

    /** 0.0 ~ 1.0 범위의 신뢰도를 NUMERIC(5,4) 에 맞게 반올림한다. */
    private static BigDecimal scale(double value) {
        return BigDecimal.valueOf(value).setScale(4, java.math.RoundingMode.HALF_UP);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** 필드가 많은 엔티티는 빌더로 만들면 값이 섞일 위험이 줄어든다. */
    public static final class Builder {
        private String plateNumber;
        private String rawText;
        private String cameraId = "CAM-01";
        private String eventType = "ENTRY";
        private double detectConfidence;
        private double ocrConfidence;
        private DecisionCode decision = DecisionCode.RETAKE;
        private String reason;
        private String imagePath;
        private double elapsedMs;
        private Vehicle vehicle;
        private OffsetDateTime recognizedAt;

        public Builder plateNumber(String value) {
            this.plateNumber = value;
            return this;
        }

        public Builder rawText(String value) {
            this.rawText = value;
            return this;
        }

        public Builder cameraId(String value) {
            this.cameraId = value;
            return this;
        }

        public Builder eventType(String value) {
            this.eventType = value;
            return this;
        }

        public Builder detectConfidence(double value) {
            this.detectConfidence = value;
            return this;
        }

        public Builder ocrConfidence(double value) {
            this.ocrConfidence = value;
            return this;
        }

        public Builder decision(DecisionCode value) {
            this.decision = value;
            return this;
        }

        public Builder reason(String value) {
            this.reason = value;
            return this;
        }

        public Builder imagePath(String value) {
            this.imagePath = value;
            return this;
        }

        public Builder elapsedMs(double value) {
            this.elapsedMs = value;
            return this;
        }

        public Builder vehicle(Vehicle value) {
            this.vehicle = value;
            return this;
        }

        public Builder recognizedAt(OffsetDateTime value) {
            this.recognizedAt = value;
            return this;
        }

        public RecognitionLog build() {
            return new RecognitionLog(this);
        }
    }

    public void linkVehicle(Vehicle vehicle) {
        this.vehicle = vehicle;
    }

    public Long getId() {
        return id;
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

    public Vehicle getVehicle() {
        return vehicle;
    }

    public OffsetDateTime getRecognizedAt() {
        return recognizedAt;
    }
}
