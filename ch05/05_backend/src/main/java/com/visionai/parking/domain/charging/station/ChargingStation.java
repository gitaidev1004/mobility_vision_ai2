package com.visionai.parking.domain.charging.station;

import com.visionai.parking.common.BaseTimeEntity;
import jakarta.persistence.*;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** 충전소 한 곳. 같은 주소에 모인 충전기들의 묶음이다. */
@Entity
@Table(name = "station")
public class ChargingStation extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "station_id")
    private Long id;

    @Column(name = "station_code", nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 200)
    private String address;

    @Column(nullable = false, length = 60)
    private String operator;

    @Column(name = "open_from", nullable = false)
    private LocalTime openFrom = LocalTime.MIDNIGHT;

    @Column(name = "open_to", nullable = false)
    private LocalTime openTo = LocalTime.MAX;

    /**
     * 충전기 목록.
     *
     * <p>지연 로딩으로 두되 목록 화면에서는 반드시 fetch join 으로 한 번에
     * 가져온다. 충전소 한 곳에 충전기가 여섯 대면 N+1 이 일곱 번의 질의가
     * 되고, 충전소가 스무 곳이면 141번이 된다.</p>
     */
    @OneToMany(mappedBy = "station", fetch = FetchType.LAZY)
    private List<Charger> chargers = new ArrayList<>();

    protected ChargingStation() {
    }

    public ChargingStation(String code, String name, String address,
                           String operator) {
        this.code = code;
        this.name = name;
        this.address = address;
        this.operator = operator;
    }

    public void rename(String name, String address) {
        this.name = name;
        this.address = address;
    }

    public Long id() {
        return id;
    }

    public String code() {
        return code;
    }

    public String name() {
        return name;
    }

    public String address() {
        return address;
    }

    public String operator() {
        return operator;
    }

    public LocalTime openFrom() {
        return openFrom;
    }

    public LocalTime openTo() {
        return openTo;
    }

    public List<Charger> chargers() {
        return chargers;
    }
}
