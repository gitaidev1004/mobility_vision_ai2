package com.visionai.parking.common;

import org.springframework.http.HttpStatus;

/**
 * 업무 오류 코드 정의.
 *
 * <p>HTTP 상태 코드만으로는 "왜 실패했는지"를 구분하기 어렵다. 업무 코드를
 * 함께 돌려주면 프런트엔드가 화면마다 다른 안내를 보여 줄 수 있다.</p>
 */
public enum ErrorCode {

    /** 요청 값 검증 실패 */
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
    /** 차량번호 형식 오류 */
    INVALID_PLATE_NUMBER(HttpStatus.BAD_REQUEST, "차량번호 형식이 올바르지 않습니다."),
    /** 조회 대상 없음 */
    VEHICLE_NOT_FOUND(HttpStatus.NOT_FOUND, "등록된 차량을 찾을 수 없습니다."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다."),
    /** 중복 등록 */
    DUPLICATE_PLATE_NUMBER(HttpStatus.CONFLICT, "이미 등록된 차량번호입니다."),
    /** AI 서버 연동 실패 */
    AI_SERVER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE,
            "AI 추론 서버에 연결할 수 없습니다."),
    AI_RECOGNITION_FAILED(HttpStatus.UNPROCESSABLE_ENTITY,
            "번호판을 인식하지 못했습니다."),

    // ---- 2장에서 추가한 주차 업무 오류 ----
    /** 주차장을 찾을 수 없음 */
    LOT_NOT_FOUND(HttpStatus.NOT_FOUND, "주차장을 찾을 수 없습니다."),
    /** 입차 기록 없이 출차 요청이 들어옴 */
    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "입차 기록을 찾을 수 없습니다."),
    /** 이미 들어와 있는 차량의 입차 요청 */
    SESSION_ALREADY_OPEN(HttpStatus.CONFLICT, "이미 입차 처리된 차량입니다."),
    /** 이미 출차한 세션에 대한 출차 요청 */
    SESSION_ALREADY_CLOSED(HttpStatus.CONFLICT, "이미 출차 처리된 주차 건입니다."),
    /** 출차 시각이 입차 시각보다 빠름 */
    INVALID_EXIT_TIME(HttpStatus.BAD_REQUEST, "출차 시각이 입차 시각보다 빠릅니다."),
    /** 활성 요금 정책이 없음 */
    FEE_POLICY_NOT_FOUND(HttpStatus.NOT_FOUND, "적용할 요금 정책이 없습니다."),
    /** 할인 코드를 찾을 수 없음 */
    DISCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND, "할인 정책을 찾을 수 없습니다."),
    /** 정기권 기간이 겹침 */
    PASS_PERIOD_OVERLAP(HttpStatus.CONFLICT, "같은 차량의 정기권 기간이 겹칩니다."),
    /** 정기권 기간이 잘못됨 */
    INVALID_PASS_PERIOD(HttpStatus.BAD_REQUEST, "정기권 종료일이 시작일보다 빠릅니다."),
    /** 이미 정산이 끝난 건 */
    ALREADY_SETTLED(HttpStatus.CONFLICT, "이미 정산이 완료된 주차 건입니다."),
    /** 결제 금액 불일치 */
    PAYMENT_AMOUNT_MISMATCH(HttpStatus.BAD_REQUEST,
            "결제 금액이 청구 금액과 다릅니다."),

    /** 그 밖의 서버 오류 */
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus status() {
        return status;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}
