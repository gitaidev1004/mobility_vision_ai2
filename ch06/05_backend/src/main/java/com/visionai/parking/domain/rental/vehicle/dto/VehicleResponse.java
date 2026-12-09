package com.visionai.parking.domain.rental.vehicle.dto;

import com.visionai.parking.domain.rental.vehicle.RentalVehicle;

/**
 * 차량 응답.
 *
 * @param id          차량 식별자
 * @param plateNumber 정규화된 차량번호
 * @param modelName   차종
 * @param grade       차급
 * @param modelYear   연식
 * @param odometerKm  누적 주행거리
 * @param status      운용 상태
 * @param statusLabel 화면에 그대로 찍을 한글 상태
 * @param rentable    지금 빌려줄 수 있는가
 */
public record VehicleResponse(Long id, String plateNumber, String modelName,
                              String grade, int modelYear, int odometerKm,
                              String status, String statusLabel, boolean rentable) {

    public static VehicleResponse of(RentalVehicle vehicle) {
        return new VehicleResponse(vehicle.getId(), vehicle.getPlateNumber(),
                vehicle.getModelName(), vehicle.getGrade(), vehicle.getModelYear(),
                vehicle.getOdometerKm(), vehicle.getStatus().name(),
                vehicle.getStatus().label(), vehicle.getStatus().rentable());
    }
}
