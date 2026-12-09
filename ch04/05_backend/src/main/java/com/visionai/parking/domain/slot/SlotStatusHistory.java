package com.visionai.parking.domain.slot;

import com.visionai.parking.domain.occupancy.policy.SlotState;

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
 * 주차면 상태가 바뀐 기록.
 *
 * <p>현재 상태만 있으면 "지금 몇 면 남았나"에는 답할 수 있지만 "아침에 몇 번
 * 들고 났나"에는 답할 수 없다. 더 중요한 것은 민원 대응이다. "10시에 분명히
 * 비어 있다고 떴는데 가 보니 차가 있었다"는 항의가 들어오면, 그 면의 그
 * 시각 이력을 꺼내 무엇이 언제 바뀌었는지 보여 줘야 한다.</p>
 *
 * <p>{@code source} 를 남기는 것이 특히 쓸모 있다. 스캔이 바꾼 것인지
 * 입출차 이벤트가 바꾼 것인지 구분되면, 둘이 자주 어긋나는 면을 찾아낼 수
 * 있고 그게 곧 카메라 점검 대상이다.</p>
 */
@Entity
@Table(name = "slot_status_history")
public class SlotStatusHistory {

    /** 상태를 바꾼 주체. */
    public enum Source {
        /** 영상 분석 결과(연속 N프레임 확정) */
        SCAN,
        /** 입차 이벤트 */
        ENTRY,
        /** 출차 이벤트 */
        EXIT,
        /** 운영자 수동 변경 */
        MANUAL,
        /** 카메라 재보정·점검 뒤 초기화 */
        RESET
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "history_id")
    private Long id;

    @Column(name = "slot_id", nullable = false)
    private Long slotId;

    @Enumerated(EnumType.STRING)
    @Column(name = "prev_state", nullable = false, length = 12)
    private SlotState prevState;

    @Enumerated(EnumType.STRING)
    @Column(name = "next_state", nullable = false, length = 12)
    private SlotState nextState;

    @Column(name = "changed_at", nullable = false)
    private OffsetDateTime changedAt;

    @Column(name = "scan_id")
    private Long scanId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 16)
    private Source source = Source.SCAN;

    @Column(name = "reason", length = 100)
    private String reason;

    protected SlotStatusHistory() {
    }

    public SlotStatusHistory(Long slotId, SlotState prevState,
                             SlotState nextState, OffsetDateTime changedAt,
                             Long scanId, Source source, String reason) {
        if (prevState == nextState) {
            // 같은 상태로의 '변경'이 쌓이면 상태 변경 횟수 통계가 망가진다.
            throw new IllegalArgumentException("상태가 바뀌지 않았다");
        }
        this.slotId = slotId;
        this.prevState = prevState;
        this.nextState = nextState;
        this.changedAt = changedAt;
        this.scanId = scanId;
        this.source = source;
        this.reason = reason;
    }

    public Long getId() {
        return id;
    }

    public Long getSlotId() {
        return slotId;
    }

    public SlotState getPrevState() {
        return prevState;
    }

    public SlotState getNextState() {
        return nextState;
    }

    public OffsetDateTime getChangedAt() {
        return changedAt;
    }

    public Long getScanId() {
        return scanId;
    }

    public Source getSource() {
        return source;
    }

    public String getReason() {
        return reason;
    }
}
