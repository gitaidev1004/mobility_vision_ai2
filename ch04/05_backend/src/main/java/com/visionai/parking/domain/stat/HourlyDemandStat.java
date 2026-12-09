package com.visionai.parking.domain.stat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 시간대별 주차 수요 집계(하루 × 24행).
 *
 * <p>원본 이벤트를 매번 세지 않고 미리 모아 두는 이유는 단순하다. 한 달치
 * 시간대별 추이를 그리려면 원본에서 수십만 행을 긁어야 하는데, 하루 24행씩
 * 모아 두면 720행만 읽으면 된다.</p>
 *
 * <p>대신 집계가 원본과 어긋날 위험이 생긴다. 그래서 4.5 (11)에서 집계를
 * 원본과 대조하는 검증 질의를 따로 둔다. 미리 모은 값은 **언제든 다시 만들 수
 * 있어야** 하고, 다시 만든 값이 전과 같은지 확인할 수 있어야 한다.</p>
 */
@Entity
@Table(name = "hourly_demand_stat")
public class HourlyDemandStat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "stat_id")
    private Long id;

    @Column(name = "lot_id", nullable = false)
    private Long lotId;

    @Column(name = "stat_date", nullable = false)
    private LocalDate statDate;

    @Column(name = "hour_of_day", nullable = false)
    private int hourOfDay;

    @Column(name = "entry_count", nullable = false)
    private int entryCount;

    @Column(name = "exit_count", nullable = false)
    private int exitCount;

    @Column(name = "peak_occupied", nullable = false)
    private int peakOccupied;

    @Column(name = "avg_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal avgRate = BigDecimal.ZERO;

    protected HourlyDemandStat() {
    }

    public HourlyDemandStat(Long lotId, LocalDate statDate, int hourOfDay,
                            int entryCount, int exitCount) {
        if (hourOfDay < 0 || hourOfDay > 23) {
            throw new IllegalArgumentException("시간은 0~23 이어야 한다");
        }
        this.lotId = lotId;
        this.statDate = statDate;
        this.hourOfDay = hourOfDay;
        this.entryCount = entryCount;
        this.exitCount = exitCount;
    }

    public void applyOccupancy(int peakOccupied, BigDecimal avgRate) {
        this.peakOccupied = peakOccupied;
        this.avgRate = avgRate;
    }

    /** 순증. 누적하면 그 시각의 재차 대수가 된다. */
    public int net() {
        return entryCount - exitCount;
    }

    public Long getId() {
        return id;
    }

    public Long getLotId() {
        return lotId;
    }

    public LocalDate getStatDate() {
        return statDate;
    }

    public int getHourOfDay() {
        return hourOfDay;
    }

    public int getEntryCount() {
        return entryCount;
    }

    public int getExitCount() {
        return exitCount;
    }

    public int getPeakOccupied() {
        return peakOccupied;
    }

    public BigDecimal getAvgRate() {
        return avgRate;
    }
}
