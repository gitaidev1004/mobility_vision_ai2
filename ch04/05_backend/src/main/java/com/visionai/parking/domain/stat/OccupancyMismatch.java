package com.visionai.parking.domain.stat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/**
 * 면 상태 집계와 입출차 집계가 어긋난 기록.
 *
 * <p>이 표의 존재 자체가 설계 선언이다. 두 숫자를 억지로 맞추지 않고
 * **어긋남을 자료로 남긴다.** 한쪽을 다른 쪽에 맞춰 덮어쓰면 그 순간 화면은
 * 깨끗해지지만, 카메라가 고장 났다는 사실도 함께 지워진다.</p>
 *
 * <p>하루치를 쌓아 보면 규칙이 드러난다. 점심마다 +8 이 나면 번호판 미인식
 * 입차가 몰리는 시간대이고, 특정 구역에서만 -5 가 나면 그 카메라의 미탐이다.</p>
 */
@Entity
@Table(name = "occupancy_mismatch")
public class OccupancyMismatch {

    /** 불일치의 원인. 세 가지로 갈린다(4.5 (8)). */
    public enum Cause {
        /** 면은 찼는데 입차 기록이 없다 → 번호판 미인식 입차 */
        UNREAD_ENTRY,
        /** 입차 기록은 있는데 면이 안 찼다 → 통로 주차 또는 면 판정 미탐 */
        OUTSIDE_SLOT,
        /** 스캔이 밀려 면 상태가 과거에 멈춰 있다 */
        SCAN_DELAY,
        /** 위 어느 쪽으로도 설명되지 않는다 */
        UNKNOWN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "mismatch_id")
    private Long id;

    @Column(name = "lot_id", nullable = false)
    private Long lotId;

    @Column(name = "detected_at", nullable = false)
    private OffsetDateTime detectedAt;

    /** 면 상태로 센 점유 대수 */
    @Column(name = "slot_based", nullable = false)
    private int slotBased;

    /** 입출차 기록으로 센 재차 대수 */
    @Column(name = "event_based", nullable = false)
    private int eventBased;

    @Column(name = "delta", nullable = false)
    private int delta;

    @Enumerated(EnumType.STRING)
    @Column(name = "cause_code", nullable = false, length = 24)
    private Cause cause;

    @Column(name = "resolved", nullable = false)
    private boolean resolved;

    @Column(name = "note", length = 200)
    private String note;

    protected OccupancyMismatch() {
    }

    public OccupancyMismatch(Long lotId, OffsetDateTime detectedAt,
                             int slotBased, int eventBased, Cause cause,
                             String note) {
        this.lotId = lotId;
        this.detectedAt = detectedAt;
        this.slotBased = slotBased;
        this.eventBased = eventBased;
        // delta 를 인자로 받지 않고 계산한다. 셋을 따로 받으면 셋이 어긋난
        // 행이 들어올 수 있고, DB 의 CHECK 가 그제야 거부한다.
        this.delta = slotBased - eventBased;
        this.cause = cause;
        this.note = note;
    }

    public void resolve(String note) {
        this.resolved = true;
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public Long getLotId() {
        return lotId;
    }

    public OffsetDateTime getDetectedAt() {
        return detectedAt;
    }

    public int getSlotBased() {
        return slotBased;
    }

    public int getEventBased() {
        return eventBased;
    }

    public int getDelta() {
        return delta;
    }

    public Cause getCause() {
        return cause;
    }

    public boolean isResolved() {
        return resolved;
    }

    public String getNote() {
        return note;
    }
}
