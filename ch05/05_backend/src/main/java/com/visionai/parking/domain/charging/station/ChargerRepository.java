package com.visionai.parking.domain.charging.station;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public interface ChargerRepository extends JpaRepository<Charger, Long> {

    Optional<Charger> findByCode(String code);

    List<Charger> findByStationIdOrderByBayCode(Long stationId);

    /**
     * 응답이 끊긴 충전기.
     *
     * <p>{@code lastOkAt} 이 null 인 경우도 포함한다. 한 번도 응답을 받지
     * 못한 충전기야말로 가장 확실한 점검 대상인데, 단순 비교만 쓰면
     * null 이 조건에서 빠져 조용히 사라진다.</p>
     */
    @Query("select c from Charger c "
            + "where c.lastOkAt is null or c.lastOkAt < :threshold "
            + "order by c.lastOkAt nulls first")
    List<Charger> findStale(@Param("threshold") OffsetDateTime threshold);

    @Query("select c from Charger c where c.state = :state order by c.bayCode")
    List<Charger> findByState(@Param("state") ChargerState state);
}
