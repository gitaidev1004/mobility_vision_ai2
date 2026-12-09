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

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 주차면 한 자리.
 */
@Entity
@Table(name = "parking_spot")
public class ParkingSpot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "spot_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "zone_id", nullable = false)
    private ParkingZone zone;

    @Column(name = "spot_code", nullable = false, length = 20)
    private String spotCode;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "spot_type", nullable = false, columnDefinition = "spot_type")
    private SpotType spotType = SpotType.NORMAL;

    /** 공사나 고장으로 쓸 수 없는 면을 표시한다. 총 주차면 수에서 빠진다. */
    @Column(name = "usable", nullable = false)
    private boolean usable = true;

    protected ParkingSpot() {
    }

    public static ParkingSpot of(ParkingZone zone, String spotCode,
                                 SpotType spotType) {
        ParkingSpot spot = new ParkingSpot();
        spot.zone = zone;
        spot.spotCode = spotCode;
        spot.spotType = spotType == null ? SpotType.NORMAL : spotType;
        return spot;
    }

    public void disable() {
        this.usable = false;
    }

    public void enable() {
        this.usable = true;
    }

    public Long getId() {
        return id;
    }

    public ParkingZone getZone() {
        return zone;
    }

    public String getSpotCode() {
        return spotCode;
    }

    public SpotType getSpotType() {
        return spotType;
    }

    public boolean isUsable() {
        return usable;
    }
}
