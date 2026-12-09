package com.visionai.parking.domain.slot;

import com.visionai.parking.domain.occupancy.policy.SlotState;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 주차면의 **현재** 상태. 안내 화면이 보는 단 하나의 표다.
 *
 * <p>스캔 이력에서 매번 최신 행을 뽑아 쓰지 않는 이유는 속도다. 잔여 공간
 * 질의는 1초에 수십 번 들어오는데, 스캔 이력에서 면마다 최신 행을 고르는
 * 질의는 면 수가 늘수록 급격히 느려진다. 현재 상태를 따로 들고 갱신하면
 * 질의가 단순한 집계 하나로 끝난다.</p>
 *
 * <p>{@code lotId} 와 {@code floorNo} 를 여기에 복제한 것도 같은 이유다.
 * 정규화 원칙에는 어긋나지만, 면이 만들어진 뒤 바뀌지 않는 값이고 조인
 * 세 번을 아낀다. 부분 인덱스
 * {@code idx_slot_free (lot_id, floor_no) WHERE state='FREE'} 가 이 두 열
 * 위에 선다.</p>
 *
 * <p>{@code pendingState} 와 {@code pendingCount} 는 히스테리시스의 중간
 * 상태다. 서버를 다시 띄워도 연속 프레임 계산을 이어 가려고 저장한다.
 * 메모리에만 두면 배포할 때마다 모든 면이 3프레임을 처음부터 다시 세고,
 * 그 6초 동안 안내가 멈춘다.</p>
 */
@Entity
@Table(name = "slot_status")
public class SlotStatus {

    /** 주차면과 1:1 이므로 slot_id 를 그대로 기본키로 쓴다. */
    @Id
    @Column(name = "slot_id")
    private Long slotId;

    @Column(name = "lot_id", nullable = false)
    private Long lotId;

    @Column(name = "floor_no", nullable = false)
    private int floorNo;

    @Column(name = "zone_id", nullable = false)
    private Long zoneId;

    @Enumerated(EnumType.STRING)
    @Column(name = "slot_type", nullable = false, length = 10)
    private SlotType slotType = SlotType.NORMAL;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 12)
    private SlotState state = SlotState.FREE;

    /** 선 침범은 상태가 아니라 표시다. 상태를 셋으로 유지하려는 설계다. */
    @Column(name = "straddling", nullable = false)
    private boolean straddling;

    /** 이 상태가 된 시각. 장기 주차·상태 고착을 가려내는 근거다. */
    @Column(name = "since_at", nullable = false)
    private OffsetDateTime sinceAt = OffsetDateTime.now();

    @Column(name = "last_scan_id")
    private Long lastScanId;

    @Column(name = "last_ioa", precision = 6, scale = 4)
    private BigDecimal lastIoa;

    /** 번호판은 분리된 경로로 들어온다. null 이어도 state 는 유효하다. */
    @Column(name = "plate_number", length = 20)
    private String plateNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "pending_state", length = 12)
    private SlotState pendingState;

    @Column(name = "pending_count", nullable = false)
    private int pendingCount;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now();

    protected SlotStatus() {
    }

    public SlotStatus(Long slotId, Long lotId, int floorNo, Long zoneId,
                      SlotType slotType) {
        this.slotId = slotId;
        this.lotId = lotId;
        this.floorNo = floorNo;
        this.zoneId = zoneId;
        this.slotType = slotType;
    }

    /**
     * 한 프레임의 판정을 받아 히스테리시스를 한 칸 돌린다.
     *
     * @return 확정 상태가 바뀌었으면 직전 상태, 아니면 null
     */
    public SlotState applyReading(SlotState observed, int confirmFrames,
                                  BigDecimal ioa, boolean straddling,
                                  Long scanId, OffsetDateTime at) {
        this.lastIoa = ioa;
        this.straddling = straddling;
        this.lastScanId = scanId;
        this.updatedAt = at;

        if (observed == SlotState.UNCERTAIN || observed == this.state) {
            // 보류는 직전 확정 상태를 뒤집을 근거가 못 된다. 이미 그 상태인
            // 경우와 묶어 연속 기록만 지운다.
            this.pendingState = null;
            this.pendingCount = 0;
            return null;
        }

        if (observed == this.pendingState) {
            this.pendingCount++;
        } else {
            this.pendingState = observed;
            this.pendingCount = 1;
        }

        if (this.pendingCount < confirmFrames) {
            return null;
        }

        SlotState previous = this.state;
        this.state = observed;
        this.pendingState = null;
        this.pendingCount = 0;
        this.sinceAt = at;
        if (observed == SlotState.FREE) {
            // 면이 비면 번호도 같이 지운다. 남겨 두면 다음 차의 번호와
            // 섞여 "누가 서 있나"가 영영 틀어진다.
            this.plateNumber = null;
        }
        return previous;
    }

    /**
     * 번호판 인식 결과를 덧붙인다. **상태는 건드리지 않는다.**
     *
     * <p>이 메서드가 state 를 바꾸지 않는다는 점이 4장 전체의 약속이다.
     * 비 오는 날 번호판을 하나도 못 읽어도 잔여 공간 안내는 멀쩡하다.</p>
     */
    public void attachPlate(String plateNumber) {
        if (this.state == SlotState.OCCUPIED && plateNumber != null
                && !plateNumber.isBlank()) {
            this.plateNumber = plateNumber;
        }
    }

    /**
     * 입출차 이벤트로 상태를 직접 바꾼다(4.5 (4)).
     *
     * <p>차단기는 카메라보다 먼저 사실을 안다. 입차 이벤트가 들어오면 스캔
     * 3프레임을 기다리지 않고 해당 면을 점유로 올린다. 다만 어느 면인지는
     * 스캔이 알려 줘야 하므로, 면이 특정된 경우에만 쓴다.</p>
     */
    public SlotState forceState(SlotState next, OffsetDateTime at) {
        if (next == this.state) {
            return null;
        }
        SlotState previous = this.state;
        this.state = next;
        this.pendingState = null;
        this.pendingCount = 0;
        this.sinceAt = at;
        this.updatedAt = at;
        return previous;
    }

    public boolean isFree() {
        return state == SlotState.FREE;
    }

    public Long getSlotId() {
        return slotId;
    }

    public Long getLotId() {
        return lotId;
    }

    public int getFloorNo() {
        return floorNo;
    }

    public Long getZoneId() {
        return zoneId;
    }

    public SlotType getSlotType() {
        return slotType;
    }

    public SlotState getState() {
        return state;
    }

    public boolean isStraddling() {
        return straddling;
    }

    public OffsetDateTime getSinceAt() {
        return sinceAt;
    }

    public Long getLastScanId() {
        return lastScanId;
    }

    public BigDecimal getLastIoa() {
        return lastIoa;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public SlotState getPendingState() {
        return pendingState;
    }

    public int getPendingCount() {
        return pendingCount;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }
}
