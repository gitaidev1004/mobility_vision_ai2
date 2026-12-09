package com.visionai.parking.domain.charging.station;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StationRepository extends JpaRepository<ChargingStation, Long> {

    Optional<ChargingStation> findByCode(String code);

    /**
     * 충전기까지 한 번에 가져온다.
     *
     * <p>fetch join 을 쓰지 않으면 충전소 목록 한 번에 충전소 수만큼
     * 추가 질의가 나간다. 대시보드가 5초마다 새로고침되므로 이 한 줄이
     * 분당 수백 건의 질의를 없앤다.</p>
     */
    @Query("select distinct s from ChargingStation s "
            + "left join fetch s.chargers c order by s.code")
    List<ChargingStation> findAllWithChargers();
}
