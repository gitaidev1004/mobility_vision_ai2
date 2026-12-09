package com.visionai.parking.domain.resident;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ResidentVehicleRepository extends JpaRepository<ResidentVehicle, Long> {

    List<ResidentVehicle> findByHouseholdIdAndStatus(Long householdId,
                                                     VehicleStatus status);

    Optional<ResidentVehicle> findByPlateNumberAndStatus(String plateNumber,
                                                         VehicleStatus status);

    long countByHouseholdIdAndStatus(Long householdId, VehicleStatus status);

    /**
     * 입차 대조에 쓸 번호만 뽑는다.
     *
     * <p>엔티티를 통째로 가져오면 차종·색상·소유자까지 메모리에 올라온다.
     * 대조에는 번호만 있으면 되고, 그 목록은 AI 서버로 나가는 값이기도
     * 하다. 필요 없는 열을 처음부터 가져오지 않는 쪽이 사고를 줄인다.</p>
     */
    @Query("select v.plateNumber from ResidentVehicle v where v.status = 'ACTIVE'")
    List<String> findActivePlateNumbers();

    @Query("select v from ResidentVehicle v where v.status = 'ACTIVE' "
            + "and v.plateNumber in :plates")
    List<ResidentVehicle> findActiveByPlateNumbers(@Param("plates") List<String> plates);
}
