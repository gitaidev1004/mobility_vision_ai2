package com.visionai.parking.domain.resident;

import java.time.OffsetDateTime;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.vehicle.VehicleUsage;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 입주민이 등록한 차량.
 *
 * <p>차량번호에 그냥 UNIQUE 를 걸면 등록을 해제한 번호를 다시 쓸 수 없다.
 * 이사 간 세대가 쓰던 번호를 새 입주민이 등록하는 일은 흔하다. 그래서
 * DB 쪽에는 status='ACTIVE' 인 행에만 걸리는 부분 유일 인덱스를 쓴다.
 * 자세한 내용은 07_database/01_create_tables.sql 에 있다.</p>
 */
@Entity
@Table(name = "resident_vehicle")
public class ResidentVehicle extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vehicle_id")
    private Long id;

    @Column(name = "household_id", nullable = false)
    private Long householdId;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(name = "plate_number", nullable = false, length = 20)
    private String plateNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "usage_type", nullable = false, length = 20)
    private VehicleUsage usageType = VehicleUsage.PRIVATE;

    @Column(name = "model_name", length = 50)
    private String modelName;

    @Column(name = "color", length = 20)
    private String color;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private VehicleStatus status = VehicleStatus.ACTIVE;

    @Column(name = "removed_at")
    private OffsetDateTime removedAt;

    protected ResidentVehicle() {
    }

    public static ResidentVehicle register(Long householdId, Long ownerId,
                                           String plateNumber, String modelName,
                                           String color) {
        ResidentVehicle vehicle = new ResidentVehicle();
        vehicle.householdId = householdId;
        vehicle.ownerId = ownerId;
        vehicle.plateNumber = plateNumber;
        vehicle.usageType = VehicleUsage.fromPlateNumber(plateNumber);
        vehicle.modelName = modelName;
        vehicle.color = color;
        return vehicle;
    }

    /** 등록을 해제한다. 행은 남기고 상태만 바꾼다. */
    public void remove(OffsetDateTime when) {
        this.status = VehicleStatus.REMOVED;
        this.removedAt = when;
    }

    /** 해제했던 등록을 되살린다. */
    public void restore() {
        this.status = VehicleStatus.ACTIVE;
        this.removedAt = null;
    }

    public void changeInfo(String modelName, String color) {
        this.modelName = modelName;
        this.color = color;
    }

    public boolean isActive() {
        return status == VehicleStatus.ACTIVE;
    }

    public Long getId() {
        return id;
    }

    public Long getHouseholdId() {
        return householdId;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public VehicleUsage getUsageType() {
        return usageType;
    }

    public String getModelName() {
        return modelName;
    }

    public String getColor() {
        return color;
    }

    public VehicleStatus getStatus() {
        return status;
    }

    public OffsetDateTime getRemovedAt() {
        return removedAt;
    }
}
