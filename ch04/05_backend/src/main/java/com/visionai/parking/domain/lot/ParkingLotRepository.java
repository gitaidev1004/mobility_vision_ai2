package com.visionai.parking.domain.lot;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 주차장 저장소. */
public interface ParkingLotRepository extends JpaRepository<ParkingLot, Long> {

    Optional<ParkingLot> findByLotCode(String lotCode);

    boolean existsByLotCode(String lotCode);
}
