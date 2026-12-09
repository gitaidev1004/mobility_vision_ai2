package com.visionai.parking.domain.parking.session.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 차량번호 수동 수정 요청.
 *
 * @param reason 수정 사유. 선택 항목으로 두지 않는다. 나중에 "왜 이 번호로
 *               바꿨는지"를 설명하지 못하면 정산 분쟁에서 근거가 없다.
 */
public record PlateCorrectionRequest(
        @NotBlank(message = "차량번호는 필수입니다.") String plateNumber,
        @NotBlank(message = "수정 사유를 입력해야 합니다.") String reason
) {
}
