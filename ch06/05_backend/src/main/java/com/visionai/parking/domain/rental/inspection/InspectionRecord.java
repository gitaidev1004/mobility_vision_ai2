package com.visionai.parking.domain.rental.inspection;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import com.visionai.parking.common.BaseTimeEntity;
import com.visionai.parking.domain.rental.contract.RentalContract;
import com.visionai.parking.domain.rental.handover.HandoverType;

/**
 * 한 시점의 차량 점검 기록.
 *
 * <p>계약 하나에 인수 점검 하나, 반납 점검 하나가 붙는다. DB 에도 (계약, 구분)
 * 유일 제약을 걸어 두 번 저장되지 않게 한다. 점검을 두 번 저장하면 비교 대상이
 * 둘이 되어 어느 쪽이 기준인지 알 수 없어진다.</p>
 */
@Entity
@Table(name = "inspection_record")
public class InspectionRecord extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false)
    private RentalContract contract;

    @Enumerated(EnumType.STRING)
    @Column(name = "handover_type", nullable = false, length = 10)
    private HandoverType handoverType;

    @Column(name = "odometer_km", nullable = false)
    private int odometerKm;

    @Column(name = "fuel_percent", nullable = false)
    private int fuelPercent;

    @Column(name = "inspector", nullable = false, length = 40)
    private String inspector;

    @Column(name = "inspected_at", nullable = false)
    private OffsetDateTime inspectedAt;

    @OneToMany(mappedBy = "record", cascade = CascadeType.ALL, orphanRemoval = true,
            fetch = FetchType.LAZY)
    private List<InspectionLine> lines = new ArrayList<>();

    protected InspectionRecord() {
    }

    public InspectionRecord(RentalContract contract, HandoverType handoverType,
                            int odometerKm, int fuelPercent, String inspector,
                            OffsetDateTime inspectedAt) {
        this.contract = contract;
        this.handoverType = handoverType;
        this.odometerKm = odometerKm;
        this.fuelPercent = fuelPercent;
        this.inspector = inspector;
        this.inspectedAt = inspectedAt;
    }

    public void addLine(InspectionItem item, ItemCondition condition, String note,
                        int photoCount) {
        lines.add(new InspectionLine(this, item, condition, note, photoCount));
    }

    /**
     * 순수 비교기가 쓰는 값 객체로 바꾼다.
     *
     * <p>엔티티를 그대로 비교기에 넘기지 않는다. 비교기가 JPA 를 알게 되는 순간
     * JDK 만으로 시험할 수 없게 되고, 지연 로딩 때문에 테스트가 터진다.</p>
     */
    public InspectionSnapshot toSnapshot() {
        List<ItemResult> results = lines.stream()
                .map(line -> new ItemResult(line.getItem(), line.getCondition(),
                        line.getNote(), line.getPhotoCount()))
                .toList();
        return new InspectionSnapshot(handoverType, odometerKm, fuelPercent, results);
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

    public int getOdometerKm() {
        return odometerKm;
    }

    public int getFuelPercent() {
        return fuelPercent;
    }

    public String getInspector() {
        return inspector;
    }

    public OffsetDateTime getInspectedAt() {
        return inspectedAt;
    }

    public List<InspectionLine> getLines() {
        return List.copyOf(lines);
    }
}
