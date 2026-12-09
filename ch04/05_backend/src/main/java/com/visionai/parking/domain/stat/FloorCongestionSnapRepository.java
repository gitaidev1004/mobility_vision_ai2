package com.visionai.parking.domain.stat;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** 층별 혼잡도 눈금 저장소. */
public interface FloorCongestionSnapRepository
        extends JpaRepository<FloorCongestionSnap, Long> {

    List<FloorCongestionSnap> findByLotIdAndCapturedAtBetweenOrderByCapturedAt(
            Long lotId, OffsetDateTime from, OffsetDateTime to);

    List<FloorCongestionSnap> findByLotIdAndFloorNoAndCapturedAtBetweenOrderByCapturedAt(
            Long lotId, int floorNo, OffsetDateTime from, OffsetDateTime to);
}
