package com.visionai.parking.domain.resident.dto;

import java.time.OffsetDateTime;

import com.visionai.parking.domain.resident.ResidentVehicle;
import com.visionai.parking.domain.resident.VehicleStatus;
import com.visionai.parking.domain.vehicle.VehicleUsage;

/** 입주민 차량 응답. */
public record VehicleResponse(Long vehicleId, Long householdId, String plateNumber,
                              VehicleUsage usageType, String usageLabel,
                              String modelName, String color, VehicleStatus status,
                              String statusLabel, OffsetDateTime createdAt) {

    public static VehicleResponse from(ResidentVehicle vehicle) {
        return new VehicleResponse(vehicle.getId(), vehicle.getHouseholdId(),
                vehicle.getPlateNumber(), vehicle.getUsageType(),
                vehicle.getUsageType().label(), vehicle.getModelName(),
                vehicle.getColor(), vehicle.getStatus(),
                vehicle.getStatus().label(), vehicle.getCreatedAt());
    }
}
