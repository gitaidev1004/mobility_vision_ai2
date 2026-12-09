package com.visionai.parking.domain.event;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 차단기에서 올라오는 입·출차 기록.
 *
 * <p>이 표는 면 상태와 **독립된 두 번째 진실**이다. 차단기는 카메라가 보지
 * 못하는 것을 알고(차가 들어왔다), 카메라는 차단기가 모르는 것을 안다
 * (어느 면에 섰다). 둘을 하나로 합치려 들면 한쪽이 틀렸을 때 그 사실 자체를
 * 알 수 없게 된다. 따로 세고 비교하는 쪽이 옳다(4.5 (8)).</p>
 *
 * <p>{@code matchedSlotId} 가 null 인 것은 오류가 아니라 정상이다. 입차
 * 시점에는 어느 면에 설지 아무도 모른다. 몇 분 뒤 점유 판정이 그 면을
 * 찾아 주면 그때 채운다.</p>
 */
@Entity
@Table(name = "entry_exit_event")
public class EntryExitEvent {

    public enum EventType {
        ENTRY, EXIT
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "event_id")
    private Long id;

    @Column(name = "lot_id", nullable = false)
    private Long lotId;

    @Column(name = "plate_number", nullable = false, length = 20)
    private String plateNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 8)
    private EventType eventType;

    @Column(name = "event_at", nullable = false)
    private OffsetDateTime eventAt;

    @Column(name = "gate_code", nullable = false, length = 20)
    private String gateCode;

    @Column(name = "recog_conf", precision = 5, scale = 4)
    private BigDecimal recognitionConfidence;

    @Column(name = "matched_slot_id")
    private Long matchedSlotId;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now();

    protected EntryExitEvent() {
    }

    public EntryExitEvent(Long lotId, String plateNumber, EventType eventType,
                          OffsetDateTime eventAt, String gateCode,
                          BigDecimal recognitionConfidence) {
        this.lotId = lotId;
        this.plateNumber = plateNumber;
        this.eventType = eventType;
        this.eventAt = eventAt;
        this.gateCode = gateCode;
        this.recognitionConfidence = recognitionConfidence;
    }

    /** 점유 판정이 이 차가 선 면을 찾아 주면 그때 붙인다. */
    public void matchSlot(Long slotId) {
        this.matchedSlotId = slotId;
    }

    public boolean isEntry() {
        return eventType == EventType.ENTRY;
    }

    public Long getId() {
        return id;
    }

    public Long getLotId() {
        return lotId;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public EventType getEventType() {
        return eventType;
    }

    public OffsetDateTime getEventAt() {
        return eventAt;
    }

    public String getGateCode() {
        return gateCode;
    }

    public BigDecimal getRecognitionConfidence() {
        return recognitionConfidence;
    }

    public Long getMatchedSlotId() {
        return matchedSlotId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
