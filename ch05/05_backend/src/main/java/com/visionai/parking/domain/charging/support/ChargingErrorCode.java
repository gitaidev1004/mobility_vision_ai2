package com.visionai.parking.domain.charging.support;

import com.visionai.parking.common.ErrorCode;
import org.springframework.http.HttpStatus;

/**
 * 5장에서 더 쓰는 업무 오류 코드.
 *
 * <p>1장의 {@code CommonErrorCode} 를 그대로 쓰되, 충전 업무에만 있는
 * 실패를 여기에 더한다. 코드를 나눠 두면 프런트엔드가 화면마다 다른
 * 안내를 띄울 수 있다. "예약이 겹칩니다"와 "충전기가 고장입니다"는
 * 사용자가 할 일이 전혀 다르다.</p>
 */
public enum ChargingErrorCode implements ErrorCode {

    CHARGER_NOT_FOUND(HttpStatus.NOT_FOUND, "충전기를 찾을 수 없습니다."),
    STATION_NOT_FOUND(HttpStatus.NOT_FOUND, "충전소를 찾을 수 없습니다."),
    VEHICLE_NOT_FOUND(HttpStatus.NOT_FOUND, "등록된 전기차를 찾을 수 없습니다."),
    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "예약을 찾을 수 없습니다."),
    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "충전 세션을 찾을 수 없습니다."),

    RESERVATION_OVERLAP(HttpStatus.CONFLICT,
            "같은 충전기에 겹치는 예약이 이미 있습니다."),
    RESERVATION_TOO_LONG(HttpStatus.BAD_REQUEST,
            "예약은 최대 4시간까지 가능합니다."),
    RESERVATION_IN_PAST(HttpStatus.BAD_REQUEST,
            "지난 시각으로는 예약할 수 없습니다."),
    CHARGER_NOT_AVAILABLE(HttpStatus.CONFLICT,
            "해당 시간에 이용할 수 없는 충전기입니다."),

    SESSION_ALREADY_OPEN(HttpStatus.CONFLICT,
            "이 충전기에 이미 진행 중인 충전 세션이 있습니다."),
    SESSION_ALREADY_CLOSED(HttpStatus.CONFLICT,
            "이미 종료된 충전 세션입니다."),
    ILLEGAL_STATE_TRANSITION(HttpStatus.CONFLICT,
            "허용되지 않는 충전기 상태 변경입니다."),

    CHARGER_UNREACHABLE(HttpStatus.SERVICE_UNAVAILABLE,
            "충전기에 연결할 수 없습니다."),
    CHARGER_DATA_STALE(HttpStatus.SERVICE_UNAVAILABLE,
            "충전기 응답이 오래되어 상태를 확인할 수 없습니다."),

    OVERSTAY_NOT_CONFIRMABLE(HttpStatus.CONFLICT,
            "장기 점유 후보가 아니므로 확정할 수 없습니다."),
    NOTIFICATION_DUPLICATED(HttpStatus.CONFLICT,
            "같은 단계의 알림이 이미 발송되었습니다.");

    private final HttpStatus status;
    private final String defaultMessage;

    ChargingErrorCode(HttpStatus status, String defaultMessage) {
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
