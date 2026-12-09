package com.visionai.parking.domain.recognition;

/**
 * AI 인식 결과에 대한 후속 처리 구분. 1장의 정의를 그대로 이어받는다.
 */
public enum DecisionCode {
    /** 자동 처리(차단기 개방, 입차 등록) */
    AUTO,
    /** 관리자 확인 필요 */
    REVIEW,
    /** 재촬영 또는 수동 입력 */
    RETAKE
}
