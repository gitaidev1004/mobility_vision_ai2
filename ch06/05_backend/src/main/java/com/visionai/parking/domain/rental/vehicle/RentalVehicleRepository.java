package com.visionai.parking.domain.rental.vehicle;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RentalVehicleRepository extends JpaRepository<RentalVehicle, Long> {

    Optional<RentalVehicle> findByPlateNumber(String plateNumber);

    boolean existsByPlateNumber(String plateNumber);

    List<RentalVehicle> findByStatus(VehicleStatus status);

    /**
     * 번호가 한 글자만 다른 차량을 찾는다.
     *
     * <p>확인 요청 화면에서 "혹시 이 차 아닌가요?"를 제시하기 위해 쓴다.
     * 자릿수가 같고 길이가 같은 차량만 후보로 본다. 비교 자체는 애플리케이션에서
     * 하므로, 여기서는 후보를 좁히는 일만 한다.</p>
     */
    @Query("select v from RentalVehicle v where length(v.plateNumber) = :len "
            + "and v.plateNumber <> :plate")
    List<RentalVehicle> findSameLengthCandidates(@Param("len") int length,
                                                 @Param("plate") String plateNumber);
}
