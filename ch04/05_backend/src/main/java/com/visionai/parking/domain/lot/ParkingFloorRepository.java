package com.visionai.parking.domain.lot;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 층 저장소. */
public interface ParkingFloorRepository
        extends JpaRepository<ParkingFloor, Long> {

    List<ParkingFloor> findByLotIdOrderByFloorNo(Long lotId);

    Optional<ParkingFloor> findByLotIdAndFloorNo(Long lotId, int floorNo);
}
