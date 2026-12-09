package com.visionai.parking.domain.resident.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 입주민 차량 등록 요청. */
public record VehicleRegisterCommand(
        @NotBlank(message = "차량번호를 입력해 주세요") @Size(max = 20) String plateNumber,
        @Size(max = 50) String modelName,
        @Size(max = 20) String color) {
}
