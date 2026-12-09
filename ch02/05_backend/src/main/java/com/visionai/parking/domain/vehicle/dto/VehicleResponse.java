package com.visionai.parking.domain.vehicle.dto;

import java.time.OffsetDateTime;

import com.visionai.parking.domain.vehicle.Vehicle;
import com.visionai.parking.domain.vehicle.VehicleUsage;

/**
 * 차량 조회 응답 DTO.
 *
 * <p>엔티티를 그대로 내려보내면 지연 로딩 때문에 직렬화 오류가 나거나,
 * 노출하면 안 되는 정보까지 같이 나간다. 필요한 값만 담아 돌려준다.</p>
 */
public record VehicleResponse(
        Long vehicleId,
        String plateNumber,
        String ownerName,
        String ownerLoginId,
        VehicleUsage usageType,
        String usageLabel,
        String modelName,
        String color,
        boolean registered,
        String memo,
        OffsetDateTime createdAt
) {

    /** 엔티티를 응답 DTO로 변환한다. */
    public static VehicleResponse from(Vehicle vehicle) {
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getPlateNumber(),
                vehicle.getOwnerName(),
                vehicle.getOwner() != null ? vehicle.getOwner().getLoginId() : null,
                vehicle.getUsageType(),
                label(vehicle.getUsageType()),
                vehicle.getModelName(),
                vehicle.getColor(),
                vehicle.isRegistered(),
                vehicle.getMemo(),
                vehicle.getCreatedAt()
        );
    }

    /** 화면에 그대로 표시할 한글 라벨. */
    private static String label(VehicleUsage usage) {
        if (usage == null) {
            return "확인 필요";
        }
        return switch (usage) {
            case PRIVATE -> "자가용";
            case COMMERCIAL -> "영업용";
            case RENTAL -> "렌터카";
            case UNKNOWN -> "확인 필요";
        };
    }
}
