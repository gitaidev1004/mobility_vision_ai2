package com.visionai.parking.domain.household.dto;

import com.visionai.parking.domain.household.Household;

/** 세대 정보 응답. */
public record HouseholdResponse(Long householdId, String buildingNo, String unitNo,
                                String display, int parkingQuota, int visitQuota,
                                boolean active) {

    public static HouseholdResponse from(Household household) {
        return new HouseholdResponse(household.getId(), household.getBuildingNo(),
                household.getUnitNo(), household.display(),
                household.getParkingQuota(), household.getVisitQuota(),
                household.isActive());
    }
}
