package com.visionai.parking.domain.stat;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

/**
 * 층별 혼잡도를 10분마다 찍어 둔 눈금.
 *
 * <p>현재 상태만 있으면 "지금 혼잡한가"에는 답하지만 "평소 이 시간엔 어떤가"
 * 에는 답하지 못한다. 이용자가 정말 알고 싶은 것은 뒤쪽이다. 지금 만차여도
 * 20분 뒤면 빠진다는 것을 알면 기다리고, 두 시간 내내 만차라면 다른 곳으로
 * 간다.</p>
 */
@Entity
@Table(name = "floor_congestion_snap")
public class FloorCongestionSnap {

    /** 혼잡도 등급. 숫자보다 등급이 먼저 읽힌다. */
    public enum Level {
        SMOOTH("여유"), NORMAL("보통"), BUSY("혼잡"), FULL("만차");

        private final String label;

        Level(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        /**
         * 점유율로 등급을 정한다.
         *
         * <p>경계를 92%로 잡은 이유가 있다. 100%를 만차로 두면 마지막 한 면을
         * 두고 여러 대가 몰려 통로가 막힌다. 92%면 80면짜리 층에서 6면쯤
         * 남았을 때 '만차'로 돌려 다른 층으로 보낸다.</p>
         */
        public static Level of(double rate) {
            if (rate >= 0.92) {
                return FULL;
            }
            if (rate >= 0.75) {
                return BUSY;
            }
            if (rate >= 0.45) {
                return NORMAL;
            }
            return SMOOTH;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "snapshot_id")
    private Long id;

    @Column(name = "lot_id", nullable = false)
    private Long lotId;

    @Column(name = "floor_no", nullable = false)
    private int floorNo;

    @Column(name = "captured_at", nullable = false)
    private OffsetDateTime capturedAt;

    @Column(name = "total_slots", nullable = false)
    private int totalSlots;

    @Column(name = "occupied_slots", nullable = false)
    private int occupiedSlots;

    @Column(name = "uncertain_slots", nullable = false)
    private int uncertainSlots;

    @Column(name = "occupancy_rate", nullable = false, precision = 5, scale = 4)
    private BigDecimal occupancyRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "level", nullable = false, length = 10)
    private Level level;

    protected FloorCongestionSnap() {
    }

    public FloorCongestionSnap(Long lotId, int floorNo,
                               OffsetDateTime capturedAt, int totalSlots,
                               int occupiedSlots, int uncertainSlots) {
        this.lotId = lotId;
        this.floorNo = floorNo;
        this.capturedAt = capturedAt;
        this.totalSlots = totalSlots;
        this.occupiedSlots = occupiedSlots;
        this.uncertainSlots = uncertainSlots;
        double rate = totalSlots == 0 ? 0.0
                : (double) occupiedSlots / totalSlots;
        this.occupancyRate = BigDecimal.valueOf(rate)
                .setScale(4, RoundingMode.HALF_UP);
        this.level = Level.of(rate);
    }

    public int freeSlots() {
        return totalSlots - occupiedSlots - uncertainSlots;
    }

    public Long getId() {
        return id;
    }

    public Long getLotId() {
        return lotId;
    }

    public int getFloorNo() {
        return floorNo;
    }

    public OffsetDateTime getCapturedAt() {
        return capturedAt;
    }

    public int getTotalSlots() {
        return totalSlots;
    }

    public int getOccupiedSlots() {
        return occupiedSlots;
    }

    public int getUncertainSlots() {
        return uncertainSlots;
    }

    public BigDecimal getOccupancyRate() {
        return occupancyRate;
    }

    public Level getLevel() {
        return level;
    }
}
