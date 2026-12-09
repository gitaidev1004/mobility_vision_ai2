package com.visionai.parking.domain.rental.photo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.InspectionItem;

public interface VehiclePhotoRepository extends JpaRepository<VehiclePhoto, Long> {

    List<VehiclePhoto> findByContractIdOrderByTakenAtAsc(Long contractId);

    List<VehiclePhoto> findByContractIdAndHandoverType(Long contractId,
                                                       HandoverType handoverType);

    List<VehiclePhoto> findByContractIdAndHandoverTypeAndInspectionItem(
            Long contractId, HandoverType handoverType, InspectionItem item);

    long countByContractIdAndHandoverType(Long contractId, HandoverType handoverType);
}
