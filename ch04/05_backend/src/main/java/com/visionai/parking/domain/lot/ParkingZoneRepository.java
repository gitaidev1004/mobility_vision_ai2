package com.visionai.parking.domain.lot;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 구역 저장소. 카메라 ID 로 찾는 조회가 가장 자주 쓰인다. */
public interface ParkingZoneRepository extends JpaRepository<ParkingZone, Long> {

    /** AI 서버가 보낸 결과에는 카메라 ID 만 들어 있다. */
    Optional<ParkingZone> findByCameraId(String cameraId);

    List<ParkingZone> findByFloorIdOrderByZoneCode(Long floorId);

    boolean existsByCameraId(String cameraId);
}
