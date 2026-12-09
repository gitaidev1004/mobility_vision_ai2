package com.visionai.parking.domain.rental.contract;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RentalContractRepository extends JpaRepository<RentalContract, Long> {

    Optional<RentalContract> findByContractNo(String contractNo);

    List<RentalContract> findByStatusOrderByRentFromAsc(ContractStatus status);

    List<RentalContract> findByCustomerIdOrderByRentFromDesc(Long customerId);

    /**
     * 같은 차량에 기간이 겹치는 진행 중 계약이 있는지 본다.
     *
     * <p>DB 에 배타 제약을 걸어 두었지만 애플리케이션에서도 검사한다. DB 제약은
     * 마지막 방어선이고, 사용자에게 보여 줄 메시지는 여기서 만들어야 한다.</p>
     */
    @Query("select c from RentalContract c where c.vehicle.id = :vehicleId "
            + "and c.status in ('RESERVED', 'PICKED_UP') "
            + "and c.rentFrom < :to and c.rentTo > :from")
    List<RentalContract> findOverlapping(@Param("vehicleId") Long vehicleId,
                                         @Param("from") OffsetDateTime from,
                                         @Param("to") OffsetDateTime to);

    /** 진행 중(예약·인수) 계약. 차량 가용 재고 계산에 쓴다. */
    @Query("select c from RentalContract c where c.vehicle.id = :vehicleId "
            + "and c.status in ('RESERVED', 'PICKED_UP')")
    List<RentalContract> findActiveByVehicle(@Param("vehicleId") Long vehicleId);

    /** 반납 예정 시각이 지났는데 아직 안 들어온 계약. */
    @Query("select c from RentalContract c where c.status = 'PICKED_UP' "
            + "and c.rentTo < :now order by c.rentTo asc")
    List<RentalContract> findOverdue(@Param("now") OffsetDateTime now);

    long countByStatus(ContractStatus status);
}
