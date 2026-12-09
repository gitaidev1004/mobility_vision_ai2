package com.visionai.parking.domain.slot;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.lot.ParkingLot;
import com.visionai.parking.domain.lot.ParkingZone;
import com.visionai.parking.domain.occupancy.policy.SlotPolygon;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 주차면 한 칸. 이 장의 모든 집계가 결국 이 표를 센다.
 *
 * <p>{@code slotPolygon} 을 jsonb 로 둔 것은 점 개수가 늘어날 여지를 남기기
 * 위해서다. 네 점이면 충분할 것 같지만, 기둥이 모서리를 가리는 면은 다섯~여섯
 * 점으로 따 두어야 IoA 가 맞는다. 열을 x1,y1,...,x4,y4 로 펼쳐 두었다면
 * 그런 면 하나 때문에 스키마를 바꿔야 한다.</p>
 *
 * <p>{@code groundX}/{@code groundY} 는 바닥 평면의 설계 좌표다. 화면 좌표는
 * 카메라를 옮기면 전부 바뀌지만 이 값은 바뀌지 않는다. 재보정이 가능한
 * 근거가 이 두 열에 있다.</p>
 */
@Entity
@Table(name = "parking_slot")
public class ParkingSlot extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "slot_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lot_id")
    private ParkingLot lot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "zone_id")
    private ParkingZone zone;

    @Column(name = "slot_code", nullable = false, length = 20)
    private String slotCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "slot_type", nullable = false, length = 10)
    private SlotType slotType = SlotType.NORMAL;

    /** 화면 좌표 다각형. [[x,y],[x,y],...] */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "slot_polygon", nullable = false, columnDefinition = "jsonb")
    private List<List<Double>> slotPolygon = new ArrayList<>();

    @Column(name = "ground_x_m")
    private Double groundX;

    @Column(name = "ground_y_m")
    private Double groundY;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected ParkingSlot() {
    }

    public ParkingSlot(ParkingLot lot, ParkingZone zone, String slotCode,
                       SlotType slotType, List<List<Double>> polygon,
                       int displayOrder) {
        this.lot = lot;
        this.zone = zone;
        this.slotCode = slotCode;
        this.slotType = slotType;
        this.displayOrder = displayOrder;
        replacePolygon(polygon);
    }

    /**
     * 면 좌표를 갈아 끼운다. 카메라 재보정 뒤에 부른다.
     *
     * <p>세 점 미만이면 넓이가 0 이 되고, IoA 의 분모가 0 이 되어 모든 면이
     * 공실로 보인다. DB 에도 같은 제약이 있지만 여기서 먼저 막는다.</p>
     */
    public final void replacePolygon(List<List<Double>> polygon) {
        if (polygon == null || polygon.size() < 3) {
            throw new IllegalArgumentException("주차면은 세 점 이상이어야 한다");
        }
        this.slotPolygon = new ArrayList<>(polygon);
    }

    /** 순수 자바 판정기가 쓰는 형태로 바꾼다. */
    public SlotPolygon toPolygon() {
        double[] flat = new double[slotPolygon.size() * 2];
        for (int index = 0; index < slotPolygon.size(); index++) {
            flat[index * 2] = slotPolygon.get(index).get(0);
            flat[index * 2 + 1] = slotPolygon.get(index).get(1);
        }
        return SlotPolygon.of(flat);
    }

    public void deactivate() {
        this.active = false;
    }

    public void changeType(SlotType slotType) {
        this.slotType = slotType;
    }

    public Long getId() {
        return id;
    }

    public ParkingLot getLot() {
        return lot;
    }

    public ParkingZone getZone() {
        return zone;
    }

    public String getSlotCode() {
        return slotCode;
    }

    public SlotType getSlotType() {
        return slotType;
    }

    public List<List<Double>> getSlotPolygon() {
        return slotPolygon;
    }

    public Double getGroundX() {
        return groundX;
    }

    public Double getGroundY() {
        return groundY;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public boolean isActive() {
        return active;
    }
}
