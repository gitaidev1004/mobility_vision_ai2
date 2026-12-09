package com.visionai.parking.domain.rental.vehicle.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 차량 등록·수정 요청.
 *
 * @param plateNumber 차량번호(정규화 전 입력 그대로 받는다)
 * @param modelName   차종
 * @param grade       차급
 * @param modelYear   연식
 * @param odometerKm  현재 누적 주행거리
 */
public record VehicleRequest(
        @NotBlank(message = "차량번호는 필수다") @Size(max = 20) String plateNumber,
        @NotBlank(message = "차종은 필수다") @Size(max = 60) String modelName,
        @NotBlank(message = "차급은 필수다") @Size(max = 30) String grade,
        @Min(value = 1990, message = "연식이 올바르지 않다") int modelYear,
        @Min(value = 0, message = "주행거리는 0 이상이어야 한다") int odometerKm) {
}
