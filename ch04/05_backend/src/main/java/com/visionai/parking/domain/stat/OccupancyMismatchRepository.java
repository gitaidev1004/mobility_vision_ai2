package com.visionai.parking.domain.stat;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** 불일치 기록 저장소. */
public interface OccupancyMismatchRepository
        extends JpaRepository<OccupancyMismatch, Long> {

    List<OccupancyMismatch> findByLotIdAndResolvedFalseOrderByDetectedAtDesc(
            Long lotId, Pageable pageable);

    List<OccupancyMismatch> findByLotIdAndDetectedAtBetween(
            Long lotId, OffsetDateTime from, OffsetDateTime to);

    long countByLotIdAndResolvedFalse(Long lotId);
}
