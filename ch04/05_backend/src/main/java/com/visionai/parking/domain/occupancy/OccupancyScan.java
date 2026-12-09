package com.visionai.parking.domain.occupancy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/**
 * 분석 한 번의 머리 정보.
 *
 * <p>{@code capturedAt} 과 {@code scannedAt} 을 따로 두는 것이 중요하다.
 * 분석이 밀리면 두 값이 벌어지고, 그 간격이 곧 안내 화면이 보여 주는 정보의
 * 나이다. 간격이 커지면 "면 상태와 입출차 기록의 불일치" 원인 가운데
 * 스캔 지연을 바로 지목할 수 있다. 한 열만 두면 어느 쪽인지 영영 모른다.</p>
 */
@Entity
@Table(name = "occupancy_scan")
public class OccupancyScan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "scan_id")
    private Long id;

    @Column(name = "lot_id", nullable = false)
    private Long lotId;

    @Column(name = "zone_id", nullable = false)
    private Long zoneId;

    @Column(name = "camera_id", nullable = false, length = 32)
    private String cameraId;

    /** 카메라가 찍은 시각 */
    @Column(name = "captured_at", nullable = false)
    private OffsetDateTime capturedAt;

    /** 업무 서버가 결과를 받은 시각 */
    @Column(name = "scanned_at", nullable = false)
    private OffsetDateTime scannedAt;

    @Column(name = "image_path", length = 200)
    private String imagePath;

    @Column(name = "model_name", nullable = false, length = 50)
    private String modelName;

    @Column(name = "condition_tag", length = 10)
    private String conditionTag;

    @Column(name = "slot_count", nullable = false)
    private int slotCount;

    @Column(name = "occupied_count", nullable = false)
    private int occupiedCount;

    @Column(name = "free_count", nullable = false)
    private int freeCount;

    @Column(name = "uncertain_count", nullable = false)
    private int uncertainCount;

    @Column(name = "elapsed_ms", nullable = false)
    private int elapsedMs;

    protected OccupancyScan() {
    }

    public OccupancyScan(Long lotId, Long zoneId, String cameraId,
                         OffsetDateTime capturedAt, OffsetDateTime scannedAt,
                         String modelName, String conditionTag,
                         int elapsedMs) {
        this.lotId = lotId;
        this.zoneId = zoneId;
        this.cameraId = cameraId;
        this.capturedAt = capturedAt;
        this.scannedAt = scannedAt;
        this.modelName = modelName;
        this.conditionTag = conditionTag;
        this.elapsedMs = elapsedMs;
    }

    /** 집계 열을 채운다. 세 값의 합이 slotCount 와 같아야 DB 가 받아 준다. */
    public void applyCounts(int occupied, int free, int uncertain) {
        this.occupiedCount = occupied;
        this.freeCount = free;
        this.uncertainCount = uncertain;
        this.slotCount = occupied + free + uncertain;
    }

    public void attachImage(String imagePath) {
        this.imagePath = imagePath;
    }

    /** 촬영에서 분석까지 걸린 시간(초). 스캔 지연 판단에 쓴다. */
    public long lagSeconds() {
        return java.time.Duration.between(capturedAt, scannedAt).getSeconds();
    }

    public Long getId() {
        return id;
    }

    public Long getLotId() {
        return lotId;
    }

    public Long getZoneId() {
        return zoneId;
    }

    public String getCameraId() {
        return cameraId;
    }

    public OffsetDateTime getCapturedAt() {
        return capturedAt;
    }

    public OffsetDateTime getScannedAt() {
        return scannedAt;
    }

    public String getImagePath() {
        return imagePath;
    }

    public String getModelName() {
        return modelName;
    }

    public String getConditionTag() {
        return conditionTag;
    }

    public int getSlotCount() {
        return slotCount;
    }

    public int getOccupiedCount() {
        return occupiedCount;
    }

    public int getFreeCount() {
        return freeCount;
    }

    public int getUncertainCount() {
        return uncertainCount;
    }

    public int getElapsedMs() {
        return elapsedMs;
    }
}
