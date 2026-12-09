package com.visionai.parking.domain.charging.recognition;

import com.visionai.parking.domain.charging.ev.EvVehicle;
import com.visionai.parking.domain.charging.station.Charger;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 카메라가 본 차량 한 건.
 *
 * <p>충전 세션과 외래키로 묶지 않았다. 묶으면 세션이 없는 관측을 저장할
 * 수 없는데, 예약도 충전도 없이 구역에 서 있는 차가 바로 그런 경우이고
 * 그것이야말로 우리가 잡아야 할 대상이다.</p>
 *
 * <p>{@code cableHint} 는 영상으로 추정한 케이블 연결이다. 컬럼 이름에
 * hint 를 넣어 둔 것은 의도된 것이다. {@code cableConnected} 라고 이름
 * 지으면 읽는 사람이 사실로 받아들이고, 머지않아 판정에 쓴다.</p>
 */
@Entity
@Table(name = "vehicle_sighting")
public class VehicleSighting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "sighting_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "charger_id", nullable = false)
    private Charger charger;

    @Column(name = "seen_at", nullable = false)
    private OffsetDateTime seenAt;

    @Column(name = "plate_number", length = 20)
    private String plateNumber;

    @Column(name = "raw_text", length = 40)
    private String rawText;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id")
    private EvVehicle vehicle;

    @Column(name = "detect_conf", precision = 4, scale = 3)
    private BigDecimal detectConf;

    @Column(name = "ocr_conf", precision = 4, scale = 3)
    private BigDecimal ocrConf;

    @Enumerated(EnumType.STRING)
    @Column(name = "cable_hint", nullable = false, length = 12)
    private CableHint cableHint = CableHint.UNSURE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private SightingDecision decision = SightingDecision.REVIEW;

    @Column(name = "image_path", length = 200)
    private String imagePath;

    protected VehicleSighting() {
    }

    public VehicleSighting(Charger charger, OffsetDateTime seenAt,
                           String plateNumber, String rawText,
                           EvVehicle vehicle, BigDecimal detectConf,
                           BigDecimal ocrConf, CableHint cableHint,
                           SightingDecision decision, String imagePath) {
        this.charger = charger;
        this.seenAt = seenAt;
        this.plateNumber = plateNumber;
        this.rawText = rawText;
        this.vehicle = vehicle;
        this.detectConf = detectConf;
        this.ocrConf = ocrConf;
        this.cableHint = cableHint == null ? CableHint.UNSURE : cableHint;
        this.decision = decision == null ? SightingDecision.REVIEW : decision;
        this.imagePath = imagePath;
    }

    /**
     * 영상 추정과 충전기 보고가 어긋나는지.
     *
     * <p>어긋남 자체가 점검 신호다. 충전기는 CHARGING 인데 영상에 케이블이
     * 안 보이면 둘 중 하나가 틀렸고, 어느 쪽이든 사람이 봐야 한다.
     * 다만 이 값만으로 장기 점유를 판정하지는 않는다.</p>
     */
    public boolean conflictsWith(boolean chargerSaysPlugged) {
        if (cableHint == CableHint.UNSURE) {
            return false;
        }
        return (cableHint == CableHint.LINKED) != chargerSaysPlugged;
    }

    public Long id() {
        return id;
    }

    public Charger charger() {
        return charger;
    }

    public OffsetDateTime seenAt() {
        return seenAt;
    }

    public String plateNumber() {
        return plateNumber;
    }

    public String rawText() {
        return rawText;
    }

    public EvVehicle vehicle() {
        return vehicle;
    }

    public BigDecimal detectConf() {
        return detectConf;
    }

    public BigDecimal ocrConf() {
        return ocrConf;
    }

    public CableHint cableHint() {
        return cableHint;
    }

    public SightingDecision decision() {
        return decision;
    }

    public String imagePath() {
        return imagePath;
    }

    /** 영상으로 본 케이블 연결 추정. */
    public enum CableHint {
        LINKED, UNLINKED, UNSURE
    }

    /** 1장 신뢰도 정책의 세 갈래. */
    public enum SightingDecision {
        AUTO, REVIEW, RETAKE
    }
}
