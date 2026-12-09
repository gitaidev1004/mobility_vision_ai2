package com.visionai.parking.common;

import org.springframework.http.HttpStatus;

/**
 * 업무 오류 코드 정의.
 *
 * <p>1장에서 만든 코드 표에 3장의 방문 예약·권한 관련 코드를 더했다.
 * 특히 거부(403)를 한 칸으로 두지 않고 세 가지로 나눈 것이 핵심이다.
 * 화면에서 "권한이 없습니다" 한 문장만 보여 주면 입주민은 무엇을
 * 잘못했는지 알 수 없고, 관리사무소도 민원을 받아 줄 수가 없다.</p>
 */
public enum ErrorCode {

    /** 요청 값 검증 실패 */
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
    INVALID_PLATE_NUMBER(HttpStatus.BAD_REQUEST, "차량번호 형식이 올바르지 않습니다."),

    /** 인증·인가 */
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해 주세요."),
    FORBIDDEN_ROLE(HttpStatus.FORBIDDEN, "이 기능을 쓸 수 있는 권한이 없습니다."),
    FORBIDDEN_HOUSEHOLD(HttpStatus.FORBIDDEN, "다른 세대의 정보는 볼 수 없습니다."),
    FORBIDDEN_OWNER(HttpStatus.FORBIDDEN, "본인이 등록한 자료만 변경할 수 있습니다."),

    /** 조회 대상 없음 */
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "사용자를 찾을 수 없습니다."),
    HOUSEHOLD_NOT_FOUND(HttpStatus.NOT_FOUND, "세대 정보를 찾을 수 없습니다."),
    VEHICLE_NOT_FOUND(HttpStatus.NOT_FOUND, "등록된 차량을 찾을 수 없습니다."),
    VISIT_NOT_FOUND(HttpStatus.NOT_FOUND, "방문 예약을 찾을 수 없습니다."),

    /** 중복·충돌 */
    DUPLICATE_PLATE_NUMBER(HttpStatus.CONFLICT, "이미 등록된 차량번호입니다."),
    DUPLICATE_VISIT(HttpStatus.CONFLICT, "같은 차량의 방문 예약 시간이 겹칩니다."),
    VISIT_STATUS_CONFLICT(HttpStatus.CONFLICT, "지금 상태에서는 할 수 없는 처리입니다."),
    VEHICLE_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "세대당 등록 가능한 차량 수를 넘었습니다."),

    /** 업무 규칙 위반 */
    INVALID_VISIT_WINDOW(HttpStatus.BAD_REQUEST, "방문 예정 시간이 올바르지 않습니다."),
    VISIT_WINDOW_CLOSED(HttpStatus.UNPROCESSABLE_ENTITY, "방문 허용 시간을 벗어났습니다."),

    /** AI 서버 연동 */
    AI_SERVER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "AI 추론 서버에 연결할 수 없습니다."),
    AI_RECOGNITION_FAILED(HttpStatus.UNPROCESSABLE_ENTITY, "번호판을 인식하지 못했습니다."),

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
