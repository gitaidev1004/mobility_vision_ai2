package com.visionai.parking.domain.occupancy;

import com.visionai.parking.domain.occupancy.policy.SlotState;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 스캔 한 번에서 주차면 한 칸이 받은 판정.
 *
 * <p>{@code rawIoa} 와 {@code ioa} 를 모두 남기는 것이 요점이다. 선에 걸친
 * 차 때문에 조정돼 0 이 된 면도 원래 얼마나 덮였는지 알아야 "왜 비었다고
 * 했느냐"에 답할 수 있다. 조정 결과만 남기면 그 면은 영영 아무 일도 없었던
 * 것처럼 보인다.</p>
 *
 * <p>{@code plateNumber} 는 번호판 경로에서 따로 들어온다. 이 열이 null
 * 이어도 {@code state} 는 완전히 유효하다. 두 신호를 한 열에 섞지 않는 것이
 * 이 설계의 핵심이고, 표 구조가 그 약속을 강제한다.</p>
 */
@Entity
@Table(name = "occupancy_detection")
public class OccupancyDetection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "detection_id")
    private Long id;

    @Column(name = "scan_id", nullable = false)
    private Long scanId;

    @Column(name = "slot_id", nullable = false)
    private Long slotId;

    @Column(name = "raw_ioa", nullable = false, precision = 6, scale = 4)
    private BigDecimal rawIoa;

    @Column(name = "ioa", nullable = false, precision = 6, scale = 4)
    private BigDecimal ioa;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 12)
    private SlotState state;

    @Column(name = "straddling", nullable = false)
    private boolean straddling;

    @Column(name = "merged", nullable = false)
    private boolean merged;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "vehicle_box", columnDefinition = "jsonb")
    private List<Double> vehicleBox;

    @Column(name = "detect_conf", precision = 5, scale = 4)
    private BigDecimal detectConfidence;

    @Column(name = "plate_number", length = 20)
    private String plateNumber;

    @Column(name = "plate_conf", precision = 5, scale = 4)
    private BigDecimal plateConfidence;

    protected OccupancyDetection() {
    }

    public OccupancyDetection(Long scanId, Long slotId, BigDecimal rawIoa,
                              BigDecimal ioa, SlotState state,
                              boolean straddling, boolean merged) {
        requireRatio(rawIoa, "rawIoa");
        requireRatio(ioa, "ioa");
        this.scanId = scanId;
        this.slotId = slotId;
        this.rawIoa = rawIoa;
        this.ioa = ioa;
        this.state = state;
        this.straddling = straddling;
        this.merged = merged;
    }

    /**
     * IoA 는 정의상 0~1 이다.
     *
     * <p>1 을 넘겼다면 면 넓이를 0 으로 나눴거나 좌표계가 어긋난 것이고,
     * 그대로 저장하면 점유율이 100%를 넘는 화면이 나간다. DB 에도 같은
     * CHECK 가 있지만, 여기서 먼저 막아야 어느 스캔이 범인인지 로그에 남는다.</p>
     */
    private static void requireRatio(BigDecimal value, String name) {
        if (value == null || value.signum() < 0
                || value.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException(
                    name + " 는 0 이상 1 이하여야 한다: " + value);
        }
    }

    public void attachVehicle(List<Double> box, BigDecimal confidence) {
        this.vehicleBox = box;
        this.detectConfidence = confidence;
    }

    /** 번호판 결합. 상태는 건드리지 않는다. */
    public void attachPlate(String plateNumber, BigDecimal confidence) {
        this.plateNumber = plateNumber;
        this.plateConfidence = confidence;
    }

    public Long getId() {
        return id;
    }

    public Long getScanId() {
        return scanId;
    }

    public Long getSlotId() {
        return slotId;
    }

    public BigDecimal getRawIoa() {
        return rawIoa;
    }

    public BigDecimal getIoa() {
        return ioa;
    }

    public SlotState getState() {
        return state;
    }

    public boolean isStraddling() {
        return straddling;
    }

    public boolean isMerged() {
        return merged;
    }

    public List<Double> getVehicleBox() {
        return vehicleBox;
    }

    public BigDecimal getDetectConfidence() {
        return detectConfidence;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public BigDecimal getPlateConfidence() {
        return plateConfidence;
    }
}
