package com.visionai.parking.domain.occupancy;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** 스캔 저장소. */
public interface OccupancyScanRepository
        extends JpaRepository<OccupancyScan, Long> {

    List<OccupancyScan> findByZoneIdOrderByCapturedAtDesc(Long zoneId,
                                                          Pageable pageable);

    Optional<OccupancyScan> findFirstByLotIdOrderByCapturedAtDesc(Long lotId);

    Optional<OccupancyScan> findFirstByCameraIdOrderByCapturedAtDesc(
            String cameraId);

    /** 같은 카메라·같은 촬영 시각이면 같은 프레임이다. 중복 방어에 쓴다. */
    boolean existsByCameraIdAndCapturedAt(String cameraId,
                                          OffsetDateTime capturedAt);

    List<OccupancyScan> findByLotIdAndCapturedAtBetween(
            Long lotId, OffsetDateTime from, OffsetDateTime to);
}
