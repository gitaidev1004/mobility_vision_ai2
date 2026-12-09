package com.visionai.parking.domain.parking.pass;

import java.time.LocalDate;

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
import com.visionai.parking.domain.parking.lot.ParkingLot;
import com.visionai.parking.domain.vehicle.PlateNumbers;

/**
 * 정기권. 기간 동안 요금을 면제받는 권리다.
 *
 * <p>기간을 날짜(LocalDate)로 둔 것은 의도된 선택이다. 정기권은 "3월 31일까지"
 * 처럼 날짜 단위로 팔리지, "3월 31일 23시 59분까지"로 팔리지 않는다. 시각으로
 * 두면 23시 50분에 들어온 차가 자정을 넘겨 나갈 때 면제 여부가 애매해진다.
 * 날짜로 두고 "출차일이 기간 안이면 면제"로 규칙을 고정했다.</p>
 */
@Entity
@Table(name = "season_pass")
public class SeasonPass extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "pass_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id", nullable = false)
    private ParkingLot lot;

    @Column(name = "plate_number", nullable = false, length = 20)
    private String plateNumber;

    @Column(name = "holder_name", length = 50)
    private String holderName;

    @Column(name = "starts_on", nullable = false)
    private LocalDate startsOn;

    @Column(name = "ends_on", nullable = false)
    private LocalDate endsOn;

    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "status", nullable = false, columnDefinition = "pass_status")
    private PassStatus status = PassStatus.ACTIVE;

    @Column(name = "price", nullable = false)
    private int price;

    @Column(name = "memo", length = 200)
    private String memo;

    protected SeasonPass() {
    }

    public static SeasonPass of(ParkingLot lot, String plateNumber,
                                String holderName, LocalDate startsOn,
                                LocalDate endsOn, int price) {
        if (endsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("종료일이 시작일보다 빠르다.");
        }
        SeasonPass pass = new SeasonPass();
        pass.lot = lot;
        pass.plateNumber = PlateNumbers.normalize(plateNumber);
        pass.holderName = holderName;
        pass.startsOn = startsOn;
        pass.endsOn = endsOn;
        pass.price = price;
        pass.status = PassStatus.ACTIVE;
        return pass;
    }

    /** 주어진 날짜에 이 정기권이 유효한지 본다. 양 끝 날짜를 포함한다. */
    public boolean coversDate(LocalDate date) {
        return status == PassStatus.ACTIVE
                && !date.isBefore(startsOn)
                && !date.isAfter(endsOn);
    }

    /** 기간을 연장한다. 겹침 검사는 서비스와 DB 제약이 함께 담당한다. */
    public void extendTo(LocalDate newEndsOn) {
        if (newEndsOn.isBefore(startsOn)) {
            throw new IllegalArgumentException("종료일이 시작일보다 빠르다.");
        }
        this.endsOn = newEndsOn;
        this.status = PassStatus.ACTIVE;
    }

    /**
     * 기간이 지난 정기권을 EXPIRED 로 내린다.
     *
     * <p>상태를 실제로 바꿔 두는 것이 중요하다. 조회할 때마다 날짜를 비교해
     * 판단하면, 기간 겹침을 막는 배타 제약이 ACTIVE 행만 보기 때문에 만료된
     * 정기권이 계속 자리를 차지해 새 정기권을 등록할 수 없다.</p>
     */
    public boolean expireIfPast(LocalDate today) {
        if (status == PassStatus.ACTIVE && endsOn.isBefore(today)) {
            this.status = PassStatus.EXPIRED;
            return true;
        }
        return false;
    }

    public void cancel(String reason) {
        this.status = PassStatus.CANCELLED;
        this.memo = reason;
    }

    public Long getId() {
        return id;
    }

    public ParkingLot getLot() {
        return lot;
    }

    public String getPlateNumber() {
        return plateNumber;
    }

    public String getHolderName() {
        return holderName;
    }

    public LocalDate getStartsOn() {
        return startsOn;
    }

    public LocalDate getEndsOn() {
        return endsOn;
    }

    public PassStatus getStatus() {
        return status;
    }

    public int getPrice() {
        return price;
    }

    public String getMemo() {
        return memo;
    }
}
