package com.visionai.parking.domain.charging.station;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;

public interface ChargerPollLogRepository
        extends JpaRepository<ChargerPollLog, Long> {

    List<ChargerPollLog> findTop20ByChargerIdOrderByPolledAtDesc(Long chargerId);

    /** 구간 안의 실패 건수. 이의 제기에 답할 때 쓴다. */
    @Query("select count(p) from ChargerPollLog p "
            + "where p.charger.id = :chargerId and p.outcome <> "
            + "com.visionai.parking.domain.charging.station.ChargerPollLog$Outcome.OK "
            + "and p.polledAt between :from and :to")
    long countFailures(@Param("chargerId") Long chargerId,
                       @Param("from") OffsetDateTime from,
                       @Param("to") OffsetDateTime to);
}
