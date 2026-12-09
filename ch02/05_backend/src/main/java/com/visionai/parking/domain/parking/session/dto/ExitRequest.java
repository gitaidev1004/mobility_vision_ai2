package com.visionai.parking.domain.parking.session.dto;

import java.time.OffsetDateTime;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 출차 이벤트 요청.
 *
 * @param allowMissingEntry 입차 기록이 없을 때 미확인 세션을 만들지 여부.
 *                          무인 출구에서는 true, 유인 창구에서는 false 로
 *                          두어 요원이 직접 확인하게 한다.
 */
public record ExitRequest(
        @NotNull(message = "주차장을 지정해야 합니다.")
        Long lotId,

        @NotBlank(message = "차량번호는 필수입니다.")
        String plateNumber,

        OffsetDateTime exitAt,
        List<String> discountCodes,
        Long recognitionLogId,
        String cameraId,
        boolean allowMissingEntry
) {

    public ExitRequest {
        discountCodes = discountCodes == null ? List.of() : List.copyOf(discountCodes);
    }
}
