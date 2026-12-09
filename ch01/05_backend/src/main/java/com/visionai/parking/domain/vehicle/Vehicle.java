package com.visionai.parking.domain.vehicle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.user.AppUser;

/**
 * 등록 차량 엔티티. vehicle 테이블과 매핑된다.
 *
 * <p>차량번호는 항상 정규화된 상태로만 저장한다. 저장 직전에 한 번 더
 * 정규화하므로, 어느 경로로 들어와도 데이터베이스에는 같은 형태가 남는다.</p>
 */
@Entity
@Table(name = "vehicle")
public class Vehicle extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vehicle_id")
    private Long id;

    @Column(name = "plate_number", nullable = false, length = 20, unique = true)
    private String plateNumber;

    @Column(name = "owner_name", length = 50)
    private String ownerName;

    /**
     * 소유자. 목록 조회에서 N+1 문제가 생기지 않도록 지연 로딩으로 둔다.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private AppUser owner;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "usage_type", nullable = false, columnDefinition = "vehicle_usage")
    private VehicleUsage usageType;

    @Column(name = "model_name", length = 50)
    private String modelName;

    @Column(name = "color", length = 20)
    private String color;

    @Column(name = "registered", nullable = false)
    private boolean registered = true;

    @Column(name = "memo", length = 200)
    private String memo;

    protected Vehicle() {
    }

    private Vehicle(String plateNumber, String ownerName, AppUser owner,
                    VehicleUsage usageType, String modelName, String color,
                    String memo) {
        this.plateNumber = PlateNumbers.normalize(plateNumber);
        this.ownerName = ownerName;
        this.owner = owner;
        this.usageType = usageType != null
                ? usageType : VehicleUsage.fromPlateNumber(this.plateNumber);
        this.modelName = modelName;
        this.color = color;
        this.memo = memo;
        this.registered = true;
    }

    public static Vehicle of(String plateNumber, String ownerName, AppUser owner,
                             VehicleUsage usageType, String modelName,
                             String color, String memo) {
        return new Vehicle(plateNumber, ownerName, owner, usageType,
                modelName, color, memo);
    }

    /** 수정 가능한 항목만 변경한다. 차량번호는 바꾸지 않는다. */
    public void update(String ownerName, VehicleUsage usageType,
                       String modelName, String color, String memo) {
        if (ownerName != null) {
            this.ownerName = ownerName;
        }
        if (usageType != null) {
            this.usageType = usageType;
        }
        if (modelName != null) {
            this.modelName = modelName;
        }
        if (color != null) {
            this.color = color;
        }
        if (memo != null) {
            this.memo = memo;
        }
    }

    public void changeOwner(AppUser owner) {
        this.owner = owner;
        if (owner != null) {
            this.ownerName = owner.getUserName();
        }
    }

    public void unregister() {
        this.registered = false;
    }

    public Long getId() {
        return id;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public AppUser getOwner() {
        return owner;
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

    public boolean isRegistered() {
        return registered;
    }

    public String getMemo() {
        return memo;
    }
}
