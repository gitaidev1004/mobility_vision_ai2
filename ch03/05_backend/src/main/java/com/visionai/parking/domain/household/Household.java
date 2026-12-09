package com.visionai.parking.domain.household;

import com.visionai.parking.common.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 세대 정보. 동·호수와 주차 배정 대수를 담는다.
 *
 * <p>'101동 701호'를 문자열 한 칸에 담지 않고 동과 호를 나눈 이유는 정렬과
 * 검색 때문이다. 문자열로 두면 '101동 1001호'가 '101동 701호'보다 앞에
 * 오고, 동별 집계도 문자열을 잘라야 한다.</p>
 */
@Entity
@Table(name = "household")
public class Household extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "household_id")
    private Long id;

    @Column(name = "building_no", nullable = false, length = 10)
    private String buildingNo;

    @Column(name = "unit_no", nullable = false, length = 10)
    private String unitNo;

    /** 세대에 배정된 주차 대수. 등록 차량 수 상한으로 쓴다. */
    @Column(name = "parking_quota", nullable = false)
    private int parkingQuota = 2;

    /** 한 달에 걸 수 있는 방문 예약 수. 0 이면 제한 없음. */
    @Column(name = "visit_quota", nullable = false)
    private int visitQuota = 0;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected Household() {
    }

    public static Household of(String buildingNo, String unitNo, int parkingQuota) {
        Household household = new Household();
        household.buildingNo = buildingNo;
        household.unitNo = unitNo;
        household.parkingQuota = parkingQuota;
        return household;
    }

    /** 화면에 쓰는 '101동 701호' 표기. */
    public String display() {
        return buildingNo + "동 " + unitNo + "호";
    }

    public Long getId() {
        return id;
    }

    public String getBuildingNo() {
        return buildingNo;
    }

    public String getUnitNo() {
        return unitNo;
    }

    public int getParkingQuota() {
        return parkingQuota;
    }

    public int getVisitQuota() {
        return visitQuota;
    }

    public boolean isActive() {
        return active;
    }
}
