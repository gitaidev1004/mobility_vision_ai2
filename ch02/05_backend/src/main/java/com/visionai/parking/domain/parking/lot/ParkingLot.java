package com.visionai.parking.domain.parking.lot;

import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.visionai.parking.common.BaseTimeEntity;

/**
 * 주차장 엔티티.
 *
 * <p>주차장을 하나로 고정하지 않고 테이블로 둔 이유가 있다. 요금 정책, 정기권,
 * 주차 세션의 유일성이 모두 "주차장 안에서" 성립하는 규칙이기 때문이다.
 * 같은 차량이 A 주차장과 B 주차장에 동시에 들어와 있는 것은 정상이지만,
 * 한 주차장에 두 번 들어와 있는 것은 오류다. lot_id 가 없으면 이 구분을
 * 데이터베이스 제약으로 표현할 수 없다.</p>
 */
@Entity
@Table(name = "parking_lot")
public class ParkingLot extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "lot_id")
    private Long id;

    @Column(name = "lot_code", nullable = false, length = 20, unique = true)
    private String lotCode;

    @Column(name = "lot_name", nullable = false, length = 60)
    private String lotName;

    @Column(name = "address", length = 200)
    private String address;

    @Column(name = "total_spots", nullable = false)
    private int totalSpots;

    @Column(name = "open_time", nullable = false)
    private LocalTime openTime = LocalTime.MIDNIGHT;

    @Column(name = "close_time", nullable = false)
    private LocalTime closeTime = LocalTime.of(23, 59, 59);

    protected ParkingLot() {
    }

    public static ParkingLot of(String lotCode, String lotName, String address,
                                int totalSpots) {
        ParkingLot lot = new ParkingLot();
        lot.lotCode = lotCode;
        lot.lotName = lotName;
        lot.address = address;
        lot.totalSpots = totalSpots;
        return lot;
    }

    public void changeCapacity(int totalSpots) {
        if (totalSpots < 0) {
            throw new IllegalArgumentException("주차면 수는 음수일 수 없다.");
        }
        this.totalSpots = totalSpots;
    }

    public Long getId() {
        return id;
    }

    public String getLotCode() {
        return lotCode;
    }

    public String getLotName() {
        return lotName;
    }

    public String getAddress() {
        return address;
    }

    public int getTotalSpots() {
        return totalSpots;
    }

    public LocalTime getOpenTime() {
        return openTime;
    }

    public LocalTime getCloseTime() {
        return closeTime;
    }
}
