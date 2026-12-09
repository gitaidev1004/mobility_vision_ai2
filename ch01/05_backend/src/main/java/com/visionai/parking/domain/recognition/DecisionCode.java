package com.visionai.parking.domain.recognition;

/**
 * AI 인식 결과에 대한 후속 처리 구분.
 * PostgreSQL 의 decision_code ENUM 타입과 짝을 이룬다.
 */
public enum DecisionCode {
    /** 자동 처리 */
    AUTO,
    /** 관리자 확인 필요 */
    REVIEW,
    /** 재촬영 또는 수동 입력 */
    RETAKE;

    /** AI 서버가 보낸 문자열을 안전하게 변환한다. */
    public static DecisionCode from(String value) {
        if (value == null) {
            return RETAKE;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return RETAKE;      // 알 수 없는 값은 보수적으로 처리한다
        }
    }

    public String label() {
        return switch (this) {
            case AUTO -> "자동 처리";
            case REVIEW -> "확인 필요";
            case RETAKE -> "재촬영 요청";
        };
    }
}
