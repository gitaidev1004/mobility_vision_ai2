package com.visionai.parking.domain.parking.lot;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * 주차 구역. 주차장을 층이나 구획으로 나눈 단위다.
 *
 * <p>구역 코드는 주차장 안에서만 유일하다. 'B1' 은 어느 건물에나 있으므로
 * 전역 유일로 걸면 두 번째 주차장을 등록할 수 없다.</p>
 */
@Entity
@Table(name = "parking_zone")
public class ParkingZone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "zone_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id", nullable = false)
    private ParkingLot lot;

    @Column(name = "zone_code", nullable = false, length = 20)
    private String zoneCode;

    @Column(name = "zone_name", nullable = false, length = 60)
    private String zoneName;

    @Column(name = "floor_level", nullable = false)
    private short floorLevel;

    protected ParkingZone() {
    }

    public static ParkingZone of(ParkingLot lot, String zoneCode,
                                 String zoneName, int floorLevel) {
        ParkingZone zone = new ParkingZone();
        zone.lot = lot;
        zone.zoneCode = zoneCode;
        zone.zoneName = zoneName;
        zone.floorLevel = (short) floorLevel;
        return zone;
    }

    public Long getId() {
        return id;
    }

    public ParkingLot getLot() {
        return lot;
    }

    public String getZoneCode() {
        return zoneCode;
    }

    public String getZoneName() {
        return zoneName;
    }

    public short getFloorLevel() {
        return floorLevel;
    }
}
