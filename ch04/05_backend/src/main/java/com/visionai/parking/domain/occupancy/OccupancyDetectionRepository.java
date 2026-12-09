package com.visionai.parking.domain.occupancy;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** 면별 판정 저장소. */
public interface OccupancyDetectionRepository
        extends JpaRepository<OccupancyDetection, Long> {

    List<OccupancyDetection> findByScanId(Long scanId);

    List<OccupancyDetection> findBySlotIdOrderByIdDesc(Long slotId,
                                                       Pageable pageable);
}
