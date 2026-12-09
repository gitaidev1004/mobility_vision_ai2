package com.visionai.parking.domain.lot;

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
 * 구역. **카메라 한 대가 보는 범위**와 일치하도록 끊는다.
 *
 * <p>구역을 카메라와 1:1 로 맞춰 두면 장애 대응이 단순해진다. "CAM-B3-B 가
 * 응답하지 않는다"가 곧 "B3 B구역 10면의 상태를 신뢰할 수 없다"가 되고,
 * 그 10면만 '확인 필요'로 돌려 안내 화면에서 빼면 된다. 카메라와 구역이
 * 엇갈리면 어느 면을 빼야 하는지 계산부터 해야 한다.</p>
 */
@Entity
@Table(name = "parking_zone")
public class ParkingZone {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "zone_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "floor_id")
    private ParkingFloor floor;

    @Column(name = "zone_code", nullable = false, length = 10)
    private String zoneCode;

    @Column(name = "zone_name", nullable = false, length = 50)
    private String zoneName;

    @Column(name = "camera_id", nullable = false, length = 32, unique = true)
    private String cameraId;

    protected ParkingZone() {
    }

    public ParkingZone(ParkingFloor floor, String zoneCode, String zoneName,
                       String cameraId) {
        this.floor = floor;
        this.zoneCode = zoneCode;
        this.zoneName = zoneName;
        this.cameraId = cameraId;
    }

    /** 카메라를 교체했을 때 쓴다. 주차면 좌표는 AI 서버가 재보정한다. */
    public void changeCamera(String cameraId) {
        this.cameraId = cameraId;
    }

    public Long getId() {
        return id;
    }

    public ParkingFloor getFloor() {
        return floor;
    }

    public String getZoneCode() {
        return zoneCode;
    }

    public String getZoneName() {
        return zoneName;
    }

    public String getCameraId() {
        return cameraId;
    }
}
