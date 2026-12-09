package com.visionai.parking.domain.charging.ev;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EvVehicleRepository extends JpaRepository<EvVehicle, Long> {

    Optional<EvVehicle> findByPlateNumber(String plateNumber);

    boolean existsByPlateNumber(String plateNumber);

    List<EvVehicle> findByActiveTrueOrderByPlateNumber();

    /** 번호 일부로 찾는다. 관리자가 뒷자리만 기억하는 경우가 많다. */
    List<EvVehicle> findByPlateNumberContainingOrderByPlateNumber(String part);
}
