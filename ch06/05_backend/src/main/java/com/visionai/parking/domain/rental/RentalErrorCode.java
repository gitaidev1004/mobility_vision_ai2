package com.visionai.parking.domain.rental;

import org.springframework.http.HttpStatus;

import com.visionai.parking.common.ErrorCode;

/**
 * 렌터카 인수·반납 업무에서만 쓰는 오류 코드.
 *
 * <p>코드 이름은 화면의 안내 문구와 1:1로 대응한다. 특히 번호 불일치 계열은
 * "막아야 하는 것"과 "사람이 확인해야 하는 것"을 다른 코드로 분리했다.
 * 같은 409 로 묶어 버리면 화면이 둘을 구분할 수 없다.</p>
 */
public enum RentalErrorCode implements ErrorCode {

    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "예약을 찾을 수 없습니다."),
    CONTRACT_NOT_FOUND(HttpStatus.NOT_FOUND, "계약을 찾을 수 없습니다."),
    CUSTOMER_NOT_FOUND(HttpStatus.NOT_FOUND, "고객 정보를 찾을 수 없습니다."),
    RENTAL_VEHICLE_NOT_FOUND(HttpStatus.NOT_FOUND, "등록된 렌터카 차량이 없습니다."),

    RESERVATION_PERIOD_INVALID(HttpStatus.BAD_REQUEST,
            "대여 종료 시각이 시작 시각보다 빠릅니다."),
    RESERVATION_OVERLAPPED(HttpStatus.CONFLICT,
            "같은 차량에 기간이 겹치는 예약이 이미 있습니다."),
    VEHICLE_ALREADY_CONTRACTED(HttpStatus.CONFLICT,
            "해당 차량에 진행 중인 계약이 있습니다."),

    CONTRACT_STATE_INVALID(HttpStatus.CONFLICT, "현재 계약 상태에서는 할 수 없는 처리입니다."),
    ALREADY_PICKED_UP(HttpStatus.CONFLICT, "이미 인수 처리된 계약입니다."),
    ALREADY_RETURNED(HttpStatus.CONFLICT, "이미 반납 처리된 계약입니다."),
    NOT_PICKED_UP_YET(HttpStatus.CONFLICT, "인수되지 않은 계약은 반납할 수 없습니다."),
    RETURN_BEFORE_PICKUP(HttpStatus.BAD_REQUEST, "반납 시각이 인수 시각보다 빠릅니다."),

    PLATE_MISMATCH(HttpStatus.CONFLICT,
            "예약 차량번호와 실제 차량번호가 다릅니다. 차량을 다시 확인해 주세요."),
    PLATE_NEEDS_REVIEW(HttpStatus.ACCEPTED,
            "차량번호가 한 글자 다릅니다. 담당자 확인이 필요합니다."),
    PLATE_UNREADABLE(HttpStatus.UNPROCESSABLE_ENTITY,
            "번호판을 읽지 못했습니다. 다시 촬영해 주세요."),
    VERIFICATION_ALREADY_CLOSED(HttpStatus.CONFLICT, "이미 처리된 확인 요청입니다."),

    ODOMETER_DECREASED(HttpStatus.BAD_REQUEST,
            "반납 주행거리가 인수 주행거리보다 작습니다."),
    INSPECTION_NOT_FOUND(HttpStatus.NOT_FOUND, "점검 기록을 찾을 수 없습니다."),
    INSPECTION_DUPLICATED(HttpStatus.CONFLICT, "같은 구분의 점검 기록이 이미 있습니다."),
    PHOTO_PATH_INVALID(HttpStatus.BAD_REQUEST, "사진 저장 경로 규칙에 맞지 않습니다."),
    PHOTO_ACCESS_DENIED(HttpStatus.FORBIDDEN, "사진을 열람할 권한이 없습니다.");

    private final HttpStatus status;
    private final String defaultMessage;

    RentalErrorCode(HttpStatus status, String defaultMessage) {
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
