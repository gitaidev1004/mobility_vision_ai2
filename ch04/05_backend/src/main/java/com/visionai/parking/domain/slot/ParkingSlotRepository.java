package com.visionai.parking.domain.slot;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 주차면 저장소. */
public interface ParkingSlotRepository extends JpaRepository<ParkingSlot, Long> {

    /** uk_slot_code (lot_id, slot_code) 와 짝을 이루는 조회. */
    Optional<ParkingSlot> findByLotIdAndSlotCode(Long lotId, String slotCode);

    boolean existsByLotIdAndSlotCode(Long lotId, String slotCode);

    List<ParkingSlot> findByZoneIdOrderByDisplayOrder(Long zoneId);

    List<ParkingSlot> findByLotIdAndActiveTrue(Long lotId);

    long countByZoneId(Long zoneId);
}
