package com.visionai.parking.domain.charging.ev;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.vehicle.PlateNumbers;
import jakarta.persistence.*;

import java.math.BigDecimal;

/**
 * 등록 전기차.
 *
 * <p>차량번호는 {@link PlateNumbers} 로 정규화한 형태만 저장한다. 공백과
 * 하이픈이 섞인 원문은 관측 기록에 남긴다. 조회 키와 원문을 한 컬럼에
 * 담으면 '12가3456' 과 '12가 3456' 이 서로 다른 차로 들어온다.</p>
 */
@Entity
@Table(name = "ev_vehicle")
public class EvVehicle extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vehicle_id")
    private Long id;

    @Column(name = "plate_number", nullable = false, unique = true, length = 20)
    private String plateNumber;

    @Column(name = "owner_name", nullable = false, length = 50)
    private String ownerName;

    @Column(name = "owner_phone", length = 20)
    private String ownerPhone;

    @Column(length = 60)
    private String model;

    @Column(name = "battery_kwh", precision = 6, scale = 1)
    private BigDecimal batteryKwh;

    @Column(length = 20)
    private String connector;

    @Enumerated(EnumType.STRING)
    @Column(name = "member_grade", nullable = false, length = 10)
    private MemberGrade memberGrade = MemberGrade.NORMAL;

    @Column(nullable = false)
    private boolean active = true;

    protected EvVehicle() {
    }

    public EvVehicle(String rawPlate, String ownerName, String ownerPhone,
                     String model, BigDecimal batteryKwh, String connector,
                     MemberGrade grade) {
        this.plateNumber = PlateNumbers.requireValid(rawPlate);
        this.ownerName = ownerName;
        this.ownerPhone = ownerPhone;
        this.model = model;
        this.batteryKwh = batteryKwh;
        this.connector = connector;
        this.memberGrade = grade == null ? MemberGrade.NORMAL : grade;
    }

    public void update(String ownerName, String ownerPhone, String model,
                       MemberGrade grade) {
        this.ownerName = ownerName;
        this.ownerPhone = ownerPhone;
        this.model = model;
        if (grade != null) {
            this.memberGrade = grade;
        }
    }

    public void deactivate() {
        this.active = false;
    }

    /** 과태료 감액 대상인지. 회원과 직원 차량에만 적용한다. */
    public boolean discountable() {
        return memberGrade != MemberGrade.NORMAL;
    }

    public Long id() {
        return id;
    }

    public String plateNumber() {
        return plateNumber;
    }

    public String ownerName() {
        return ownerName;
    }

    public String ownerPhone() {
        return ownerPhone;
    }

    public String model() {
        return model;
    }

    public BigDecimal batteryKwh() {
        return batteryKwh;
    }

    public String connector() {
        return connector;
    }

    public MemberGrade memberGrade() {
        return memberGrade;
    }

    public boolean active() {
        return active;
    }

    /** 회원 등급. 과태료 감액과 예약 우선권이 달라진다. */
    public enum MemberGrade {
        NORMAL("일반"), MEMBER("회원"), STAFF("직원");

        private final String label;

        MemberGrade(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
