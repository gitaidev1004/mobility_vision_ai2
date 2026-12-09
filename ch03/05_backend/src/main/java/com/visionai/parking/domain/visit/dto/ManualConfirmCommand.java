package com.visionai.parking.domain.visit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 관리자가 번호를 손으로 확정할 때 쓰는 요청. */
public record ManualConfirmCommand(
        @NotBlank @Size(max = 20) String gateCode,
        @NotBlank(message = "확정할 차량번호를 입력해 주세요")
        @Size(max = 20) String plateNumber,
        Long alertId) {
}
