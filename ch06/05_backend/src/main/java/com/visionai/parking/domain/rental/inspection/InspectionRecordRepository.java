package com.visionai.parking.domain.rental.inspection;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.visionai.parking.domain.rental.handover.HandoverType;

public interface InspectionRecordRepository extends JpaRepository<InspectionRecord, Long> {

    Optional<InspectionRecord> findByContractIdAndHandoverType(Long contractId,
                                                               HandoverType handoverType);

    boolean existsByContractIdAndHandoverType(Long contractId, HandoverType handoverType);

    List<InspectionRecord> findByContractIdOrderByInspectedAtAsc(Long contractId);

    /** 특정 항목이 손상으로 기록된 계약을 찾는다. 차량별 손상 이력에 쓴다. */
    @Query("select r from InspectionRecord r join r.lines l "
            + "where l.item = :item and l.condition <> 'OK' "
            + "order by r.inspectedAt desc")
    List<InspectionRecord> findDamagedBy(@Param("item") InspectionItem item);
}
