package com.visionai.parking.domain.parking.lot;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 주차면 저장소. 2장에서는 집계에만 쓴다. */
public interface ParkingSpotRepository extends JpaRepository<ParkingSpot, Long> {

    /** 주차장의 사용 가능한 총 주차면 수를 센다. */
    @Query("""
            select count(s) from ParkingSpot s
            where s.zone.lot.id = :lotId and s.usable = true
            """)
    long countUsableByLot(@Param("lotId") Long lotId);

    /** 종류별 주차면 수를 센다. 대시보드의 구역 현황에 쓴다. */
    @Query("""
            select s.spotType, count(s) from ParkingSpot s
            where s.zone.lot.id = :lotId and s.usable = true
            group by s.spotType
            """)
    java.util.List<Object[]> countByType(@Param("lotId") Long lotId);
}
