package com.visionai.parking.common;

import java.time.OffsetDateTime;

/**
 * 모든 REST API가 공통으로 사용하는 응답 봉투(envelope).
 *
 * <p>성공과 실패의 모양을 통일해 두면 프런트엔드가 분기 처리를 한곳에서만
 * 하면 된다. record 를 쓰면 불변 객체와 접근자가 자동으로 만들어진다.</p>
 *
 * @param success   처리 성공 여부
 * @param data      성공 시 실제 데이터(실패 시 null)
 * @param code      실패 시 오류 코드(성공 시 null)
 * @param message   사람이 읽을 메시지
 * @param timestamp 응답 생성 시각
 */
public record ApiResponse<T>(
        boolean success,
        T data,
        String code,
        String message,
        OffsetDateTime timestamp
) {

    /** 데이터만 담아 성공 응답을 만든다. */
    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, "요청을 정상 처리했습니다.",
                OffsetDateTime.now());
    }

    /** 메시지를 직접 지정하는 성공 응답. */
    public static <T> ApiResponse<T> ok(T data, String message) {
        return new ApiResponse<>(true, data, null, message, OffsetDateTime.now());
    }

    /** 오류 코드와 메시지를 담은 실패 응답. */
    public static <T> ApiResponse<T> fail(ErrorCode errorCode, String message) {
        return new ApiResponse<>(false, null, errorCode.name(), message,
                OffsetDateTime.now());
    }
}
