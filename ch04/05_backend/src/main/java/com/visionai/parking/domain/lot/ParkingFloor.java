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
 * 층. 안내 화면이 가장 자주 묶는 단위다.
 *
 * <p>{@code totalSlots} 를 들고 있는 것은 의도한 중복이다. 층별 잔여 공간을
 * 보여 줄 때마다 면을 세면 질의가 하나 더 붙는다. 면 수는 공사하지 않는 한
 * 바뀌지 않으므로 저장해 두고, 면을 등록·해제할 때만 다시 센다.</p>
 */
@Entity
@Table(name = "parking_floor")
public class ParkingFloor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "floor_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lot_id")
    private ParkingLot lot;

    @Column(name = "floor_no", nullable = false)
    private int floorNo;

    /** 화면에 그대로 쓰는 표기. B1, B2 처럼 숫자와 다를 수 있다. */
    @Column(name = "floor_label", nullable = false, length = 10)
    private String floorLabel;

    @Column(name = "total_slots", nullable = false)
    private int totalSlots;

    protected ParkingFloor() {
    }

    public ParkingFloor(ParkingLot lot, int floorNo, String floorLabel) {
        this.lot = lot;
        this.floorNo = floorNo;
        this.floorLabel = floorLabel;
    }

    public void refreshSlotCount(int count) {
        this.totalSlots = count;
    }

    public Long getId() {
        return id;
    }

    public ParkingLot getLot() {
        return lot;
    }

    public int getFloorNo() {
        return floorNo;
    }

    public String getFloorLabel() {
        return floorLabel;
    }

    public int getTotalSlots() {
        return totalSlots;
    }
}
