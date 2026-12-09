package com.visionai.parking.domain.lot;

import com.visionai.parking.common.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;

/**
 * 주차장. 계층의 꼭대기다.
 *
 * <p>이 교재는 주차장 한 곳만 다루지만 표는 여러 곳을 담을 수 있게 둔다.
 * 주차면 번호의 유일성을 "주차장 안에서만" 보장하는 설계가 여기서 나온다.
 * B1-A-01 은 어느 건물에나 있는 번호라 전역 유일로 두면 두 번째 주차장을
 * 못 넣는다.</p>
 */
@Entity
@Table(name = "parking_lot")
public class ParkingLot extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "lot_id")
    private Long id;

    @Column(name = "lot_code", nullable = false, length = 32, unique = true)
    private String lotCode;

    @Column(name = "lot_name", nullable = false, length = 100)
    private String lotName;

    @Column(name = "address", length = 200)
    private String address;

    @Column(name = "total_floors", nullable = false)
    private int totalFloors;

    @Column(name = "opened_at")
    private LocalDate openedAt;

    protected ParkingLot() {
    }

    public ParkingLot(String lotCode, String lotName, String address,
                      int totalFloors) {
        this.lotCode = lotCode;
        this.lotName = lotName;
        this.address = address;
        this.totalFloors = totalFloors;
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

    public int getTotalFloors() {
        return totalFloors;
    }

    public LocalDate getOpenedAt() {
        return openedAt;
    }
}
