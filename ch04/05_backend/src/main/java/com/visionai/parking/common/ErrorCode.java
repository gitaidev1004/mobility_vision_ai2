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
    // ---- 4장에서 더한 코드 --------------------------------------------
    /** 주차면을 찾을 수 없음 */
    SLOT_NOT_FOUND(HttpStatus.NOT_FOUND, "주차면을 찾을 수 없습니다."),
    LOT_NOT_FOUND(HttpStatus.NOT_FOUND, "주차장을 찾을 수 없습니다."),
    ZONE_NOT_FOUND(HttpStatus.NOT_FOUND, "구역을 찾을 수 없습니다."),
    /** 같은 주차장에 같은 주차면 번호 */
    DUPLICATE_SLOT_CODE(HttpStatus.CONFLICT, "이미 등록된 주차면 번호입니다."),
    /** 같은 카메라를 두 구역에 */
    DUPLICATE_CAMERA(HttpStatus.CONFLICT, "이미 다른 구역에 등록된 카메라입니다."),
    /** 같은 프레임이 두 번 들어옴 */
    DUPLICATE_SCAN(HttpStatus.CONFLICT, "이미 처리한 스캔입니다."),
    /** 미래 시각 스캔 */
    SCAN_TIME_INVALID(HttpStatus.BAD_REQUEST, "스캔 시각이 올바르지 않습니다."),
    /** IoA 가 0~1 범위를 벗어남 */
    INVALID_IOA(HttpStatus.BAD_REQUEST, "점유 지표(IoA)가 허용 범위를 벗어났습니다."),
    /** 주차면 다각형이 세 점 미만 */
    INVALID_POLYGON(HttpStatus.BAD_REQUEST, "주차면은 세 점 이상이어야 합니다."),
    /** 집계와 원본이 어긋남 */
    AGGREGATE_MISMATCH(HttpStatus.CONFLICT, "집계 값이 원본과 일치하지 않습니다."),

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
