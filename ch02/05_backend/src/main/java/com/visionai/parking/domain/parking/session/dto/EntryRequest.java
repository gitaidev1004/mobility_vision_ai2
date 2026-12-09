package com.visionai.parking.domain.parking.session.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 입차 이벤트 요청.
 *
 * @param lotId            주차장 식별자
 * @param plateNumber      인식되었거나 입력된 차량번호
 * @param entryAt          입차 시각(없으면 서버 시각을 쓴다)
 * @param recognitionLogId AI 인식 로그 식별자(수동 입력이면 null)
 * @param cameraId         입차 카메라 식별자
 */
public record EntryRequest(
        @NotNull(message = "주차장을 지정해야 합니다.")
        Long lotId,

        @NotBlank(message = "차량번호는 필수입니다.")
        String plateNumber,

        // 시각을 요청에서 받는 이유는 재처리 때문이다. 네트워크 장애로 쌓인
        // 이벤트를 나중에 몰아서 보낼 때, 서버 시각을 쓰면 모든 차량이 같은
        // 시각에 입차한 것이 되어 주차 시간이 전부 틀어진다.
        OffsetDateTime entryAt,

        Long recognitionLogId,
        String cameraId
) {
}
