package com.visionai.parking.domain.household;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface HouseholdRepository extends JpaRepository<Household, Long> {

    Optional<Household> findByBuildingNoAndUnitNo(String buildingNo, String unitNo);

    List<Household> findByBuildingNoOrderByUnitNoAsc(String buildingNo);
}
