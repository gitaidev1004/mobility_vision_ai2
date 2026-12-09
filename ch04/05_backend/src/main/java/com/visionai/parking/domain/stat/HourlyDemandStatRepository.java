package com.visionai.parking.domain.stat;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 시간대별 수요 집계 저장소. */
public interface HourlyDemandStatRepository
        extends JpaRepository<HourlyDemandStat, Long> {

    List<HourlyDemandStat> findByLotIdAndStatDateOrderByHourOfDay(
            Long lotId, LocalDate statDate);

    Optional<HourlyDemandStat> findByLotIdAndStatDateAndHourOfDay(
            Long lotId, LocalDate statDate, int hourOfDay);

    void deleteByLotIdAndStatDate(Long lotId, LocalDate statDate);
}
