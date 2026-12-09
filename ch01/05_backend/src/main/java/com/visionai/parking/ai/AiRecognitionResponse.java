package com.visionai.parking.ai;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * AI 추론 서버가 돌려주는 JSON을 받는 DTO.
 *
 * <p>FastAPI 는 snake_case 로 필드를 내려보내므로 {@code @JsonProperty} 로
 * 자바의 camelCase 와 짝을 맞춘다. 서버 양쪽의 표기 규칙을 억지로 통일하는
 * 것보다, 경계에서 한 번 변환하는 편이 유지보수에 좋다.</p>
 */
public record AiRecognitionResponse(
        boolean success,
        @JsonProperty("plate_number") String plateNumber,
        String decision,
        String reason,
        double score,
        List<Candidate> candidates,
        @JsonProperty("image_path") String imagePath,
        @JsonProperty("camera_id") String cameraId,
        @JsonProperty("event_type") String eventType,
        @JsonProperty("elapsed_ms") double elapsedMs,
        @JsonProperty("recognized_at") LocalDateTime recognizedAt
) {

    /** 번호판 후보 하나. */
    public record Candidate(
            Box box,
            @JsonProperty("detect_confidence") double detectConfidence,
            @JsonProperty("ocr_confidence") double ocrConfidence,
            @JsonProperty("raw_text") String rawText,
            @JsonProperty("plate_number") String plateNumber,
            String pattern,
            boolean valid
    ) {
    }

    /** 번호판 영역 좌표. */
    public record Box(int x1, int y1, int x2, int y2) {
    }

    /** 가장 점수가 높은 후보를 돌려준다. 후보가 없으면 null. */
    public Candidate bestCandidate() {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        return candidates.stream()
                .max((a, b) -> Double.compare(
                        a.detectConfidence() * a.ocrConfidence(),
                        b.detectConfidence() * b.ocrConfidence()))
                .orElse(null);
    }

    /** 자동 처리 가능 여부. */
    public boolean isAuto() {
        return "AUTO".equals(decision);
    }
}
