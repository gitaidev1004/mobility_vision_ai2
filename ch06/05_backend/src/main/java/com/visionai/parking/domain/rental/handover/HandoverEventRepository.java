package com.visionai.parking.domain.rental.handover;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HandoverEventRepository extends JpaRepository<HandoverEvent, Long> {

    List<HandoverEvent> findByContractIdOrderByOccurredAtAsc(Long contractId);

    Optional<HandoverEvent> findByContractIdAndHandoverType(Long contractId,
                                                            HandoverType handoverType);

    boolean existsByContractIdAndHandoverType(Long contractId, HandoverType handoverType);

    /** 판정별 건수. 운영 통계 화면이 쓴다. */
    @Query("select e.matchVerdict, count(e) from HandoverEvent e group by e.matchVerdict")
    List<Object[]> countByVerdict();

    /** 사람이 확인해 통과시킨 건. 감사 대상이다. */
    @Query("select e from HandoverEvent e where e.manualApproved = true "
            + "order by e.occurredAt desc")
    List<HandoverEvent> findManualApprovals();

    @Query("select e from HandoverEvent e where e.contract.vehicle.id = :vehicleId "
            + "order by e.occurredAt desc")
    List<HandoverEvent> findByVehicle(@Param("vehicleId") Long vehicleId);
}
