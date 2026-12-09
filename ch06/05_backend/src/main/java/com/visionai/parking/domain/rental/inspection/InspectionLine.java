package com.visionai.parking.domain.rental.inspection;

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

/**
 * 점검 기록의 항목 한 줄.
 *
 * <p>항목을 JSON 한 덩어리로 저장하면 "타이어가 파손으로 기록된 계약을 모두
 * 찾아라" 같은 질의가 불가능해진다. 비교와 집계가 목적인 데이터는 행으로 둔다.</p>
 */
@Entity
@Table(name = "inspection_line")
public class InspectionLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "record_id", nullable = false)
    private InspectionRecord record;

    @Enumerated(EnumType.STRING)
    @Column(name = "inspection_item", nullable = false, length = 24)
    private InspectionItem item;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_condition", nullable = false, length = 12)
    private ItemCondition condition;

    @Column(name = "note", length = 200)
    private String note;

    @Column(name = "photo_count", nullable = false)
    private int photoCount;

    protected InspectionLine() {
    }

    InspectionLine(InspectionRecord record, InspectionItem item,
                   ItemCondition condition, String note, int photoCount) {
        this.record = record;
        this.item = item;
        this.condition = condition;
        this.note = note == null ? "" : note;
        this.photoCount = photoCount;
    }

    public Long getId() {
        return id;
    }

    public InspectionRecord getRecord() {
        return record;
    }

    public InspectionItem getItem() {
        return item;
    }

    public ItemCondition getCondition() {
        return condition;
    }

    public String getNote() {
        return note;
    }

    public int getPhotoCount() {
        return photoCount;
    }
}
