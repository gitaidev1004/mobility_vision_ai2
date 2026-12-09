package com.visionai.parking.domain.rental.photo;

import java.time.OffsetDateTime;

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

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.rental.contract.RentalContract;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.InspectionItem;

/**
 * 차량 사진 메타데이터.
 *
 * <p>사진 파일 자체는 DB 에 넣지 않는다. 바이트를 DB 에 넣으면 백업이 금세
 * 수십 기가가 되고, 복구 시간이 업무 중단 시간이 된다. 여기에는 경로와
 * 누가 언제 올렸는지만 둔다.</p>
 */
@Entity
@Table(name = "vehicle_photo")
public class VehiclePhoto extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false)
    private RentalContract contract;

    @Enumerated(EnumType.STRING)
    @Column(name = "handover_type", nullable = false, length = 10)
    private HandoverType handoverType;

    @Enumerated(EnumType.STRING)
    @Column(name = "inspection_item", nullable = false, length = 24)
    private InspectionItem inspectionItem;

    @Column(name = "storage_path", nullable = false, length = 200, unique = true)
    private String storagePath;

    @Column(name = "byte_size", nullable = false)
    private long byteSize;

    @Column(name = "taken_at", nullable = false)
    private OffsetDateTime takenAt;

    @Column(name = "uploaded_by", nullable = false, length = 40)
    private String uploadedBy;

    protected VehiclePhoto() {
    }

    public VehiclePhoto(RentalContract contract, HandoverType handoverType,
                        InspectionItem item, String storagePath, long byteSize,
                        OffsetDateTime takenAt, String uploadedBy) {
        if (!PhotoPathRule.valid(storagePath)) {
            throw new RentalRuleException("PHOTO_PATH_INVALID",
                    "경로 규칙에 맞지 않는다: " + storagePath);
        }
        if (!storagePath.startsWith(contract.getContractNo() + "/")) {
            throw new RentalRuleException("PHOTO_PATH_INVALID",
                    "다른 계약의 경로에 사진을 붙일 수 없다");
        }
        this.contract = contract;
        this.handoverType = handoverType;
        this.inspectionItem = item;
        this.storagePath = storagePath;
        this.byteSize = byteSize;
        this.takenAt = takenAt;
        this.uploadedBy = uploadedBy;
    }

    public Long getId() {
        return id;
    }

    public RentalContract getContract() {
        return contract;
    }

    public HandoverType getHandoverType() {
        return handoverType;
    }

    public InspectionItem getInspectionItem() {
        return inspectionItem;
    }

    public String getStoragePath() {
        return storagePath;
    }

    public long getByteSize() {
        return byteSize;
    }

    public OffsetDateTime getTakenAt() {
        return takenAt;
    }

    public String getUploadedBy() {
        return uploadedBy;
    }
}
