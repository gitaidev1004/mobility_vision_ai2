package com.visionai.parking.domain.rental.vehicle;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.rental.RentalErrorCode;
import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.vehicle.PlateNumbers;
import com.visionai.parking.domain.vehicle.VehicleUsage;

/**
 * 보유 렌터카 한 대.
 *
 * <p>차량번호는 반드시 정규화해 저장한다. 담당자가 '34허 1721' 처럼 공백을
 * 넣어 등록하면, AI 가 읽은 '34허1721' 과 영원히 만나지 못한다.</p>
 */
@Entity
@Table(name = "rental_vehicle")
public class RentalVehicle extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 정규화된 차량번호. 유일 제약이 걸려 있다. */
    @Column(name = "plate_number", nullable = false, length = 16, unique = true)
    private String plateNumber;

    @Column(name = "model_name", nullable = false, length = 60)
    private String modelName;

    @Column(name = "grade", nullable = false, length = 30)
    private String grade;

    @Column(name = "model_year", nullable = false)
    private int modelYear;

    /** 현재 누적 주행거리. 반납 점검 때마다 갱신한다. */
    @Column(name = "odometer_km", nullable = false)
    private int odometerKm;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private VehicleStatus status = VehicleStatus.AVAILABLE;

    @Enumerated(EnumType.STRING)
    @Column(name = "usage_type", nullable = false, length = 20)
    private VehicleUsage usageType = VehicleUsage.RENTAL;

    protected RentalVehicle() {
    }

    public RentalVehicle(String plateNumber, String modelName, String grade,
                         int modelYear, int odometerKm) {
        String normalized = PlateNumbers.normalize(plateNumber);
        if (!PlateNumbers.isValid(normalized)) {
            throw new RentalRuleException("INVALID_PLATE_NUMBER",
                    "차량번호 형식이 올바르지 않다: " + plateNumber);
        }
        if (odometerKm < 0) {
            throw new RentalRuleException(RentalErrorCode.ODOMETER_DECREASED.name(),
                    "주행거리는 음수가 될 수 없다");
        }
        this.plateNumber = normalized;
        this.modelName = modelName;
        this.grade = grade;
        this.modelYear = modelYear;
        this.odometerKm = odometerKm;
        this.usageType = VehicleUsage.fromPlateNumber(normalized);
    }

    /** 반납 점검에서 읽은 계기판 값으로 누적 주행거리를 올린다. */
    public void updateOdometer(int kilometers) {
        if (kilometers < this.odometerKm) {
            throw new RentalRuleException(RentalErrorCode.ODOMETER_DECREASED.name(),
                    String.format("주행거리가 줄었다: %,dkm → %,dkm", this.odometerKm, kilometers));
        }
        this.odometerKm = kilometers;
    }

    public void changeStatus(VehicleStatus next) {
        this.status = next;
    }

    /** 렌터카 용도 문자(허·하·호)를 쓰는 번호판인가. */
    public boolean hasRentalPlate() {
        return usageType == VehicleUsage.RENTAL;
    }

    public Long getId() {
        return id;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public String getModelName() {
        return modelName;
    }

    public String getGrade() {
        return grade;
    }

    public int getModelYear() {
        return modelYear;
    }

    public int getOdometerKm() {
        return odometerKm;
    }

    public VehicleStatus getStatus() {
        return status;
    }

    public VehicleUsage getUsageType() {
        return usageType;
    }
}
