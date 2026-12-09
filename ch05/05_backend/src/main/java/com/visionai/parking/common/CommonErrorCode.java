package com.visionai.parking.common;

import org.springframework.http.HttpStatus;

/**
 * 전 장이 함께 쓰는 공통 오류 코드.
 *
 * <p>1장에서 만든 것을 그대로 쓴다. 다만 5장에서 한 가지를 고쳤다. 원래는
 * 이 enum 이 곧 {@code ErrorCode} 였는데, 장마다 고유한 오류 코드를 더해야
 * 하는데 자바 enum 은 상속이 안 된다. 그래서 {@code ErrorCode} 를 인터페이스로
 * 빼고 이 enum 이 그것을 구현하게 바꿨다. 이제 각 장은 자기 코드 enum 을
 * 만들어 같은 인터페이스를 구현하면 되고, 전역 예외 처리기는 고치지
 * 않아도 된다.</p>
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
    public String defaultMessage() {
        return defaultMessage;
    }
}
