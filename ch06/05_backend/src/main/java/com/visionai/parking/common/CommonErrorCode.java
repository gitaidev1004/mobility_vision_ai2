package com.visionai.parking.common;

import org.springframework.http.HttpStatus;

/**
 * 모든 장이 함께 쓰는 공통 오류 코드(1장 자산).
 */
public enum CommonErrorCode implements ErrorCode {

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
    /** 그 밖의 서버 오류 */
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String defaultMessage;

    CommonErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String defaultMessage() {
        return defaultMessage;
    }
}
