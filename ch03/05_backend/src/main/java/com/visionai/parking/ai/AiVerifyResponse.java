package com.visionai.parking.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * AI 서버의 차량 확인 응답.
 *
 * <p>파이썬 쪽은 snake_case, 자바 쪽은 camelCase 를 쓴다. 어느 한쪽에
 * 맞추라고 요구하면 두 팀 모두 자기 언어의 관례를 어기게 된다. 경계에서
 * 한 번 바꿔 주는 편이 낫고, 그 변환을 이 record 의 {@code from} 하나에
 * 모아 둔다.</p>
 */
public record AiVerifyResponse(String plateNumber, String rawText,
                               String visitClass, String matchedPlate,
                               String decision, String reason,
                               boolean needsReview, List<String> candidates,
                               double detectConfidence, double ocrConfidence,
                               double elapsedMs) {

    @SuppressWarnings("unchecked")
    public static AiVerifyResponse from(Map<String, Object> body) {
        List<String> candidates = new ArrayList<>();
        Object raw = body.get("candidates");
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    candidates.add(String.valueOf(map.get("plate")));
                }
            }
        }
        return new AiVerifyResponse(
                text(body, "plate_number"), text(body, "raw_text"),
                text(body, "visit_class"), text(body, "matched_plate"),
                text(body, "decision"), text(body, "reason"),
                Boolean.TRUE.equals(body.get("needs_review")), candidates,
                number(body, "detect_confidence"), number(body, "ocr_confidence"),
                number(body, "elapsed_ms"));
    }

    /** AI 서버가 응답하지 않을 때 쓰는 안전한 기본값. */
    public static AiVerifyResponse unavailable() {
        return new AiVerifyResponse("", "", "UNREADABLE", null, "RETAKE",
                "AI 서버에 연결하지 못했습니다.", true, List.of(), 0.0, 0.0, 0.0);
    }

    private static String text(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static double number(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value instanceof Number n ? n.doubleValue() : 0.0;
    }
}
