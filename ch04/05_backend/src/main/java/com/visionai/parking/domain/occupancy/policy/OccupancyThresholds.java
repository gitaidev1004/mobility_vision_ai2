package com.visionai.parking.domain.occupancy.policy;

/**
 * 점유 판정 임계값.
 *
 * <p>AI 서버의 {@code OccupancyThresholds} 와 같은 값을 갖는다. 두 곳의 값이
 * 어긋나면 같은 스캔을 두 서버가 다르게 읽으므로, 운영에서는 이 값을 DB 의
 * 주차장 설정에서 읽어 양쪽에 내려보낸다.</p>
 *
 * @param occupiedIoa   이 값 이상이면 점유
 * @param freeIoa       이 값 이하면 공실
 * @param straddleIoa   두 면이 모두 이 값 이상이면 선 침범 후보
 * @param confirmFrames 상태를 바꾸는 데 필요한 연속 프레임 수
 * @param mergeAreaRatio 박스가 면보다 이 배 이상 크면 두 대가 붙은 것으로 본다
 */
public record OccupancyThresholds(
        double occupiedIoa,
        double freeIoa,
        double straddleIoa,
        int confirmFrames,
        double mergeAreaRatio
) {

    /** 이 교재가 측정으로 고른 기본값. 4.3 (6)에 근거가 있다. */
    public static OccupancyThresholds defaults() {
        return new OccupancyThresholds(0.55, 0.20, 0.35, 3, 1.35);
    }

    public OccupancyThresholds {
        if (!(freeIoa > 0.0 && freeIoa < occupiedIoa && occupiedIoa <= 1.0)) {
            throw new IllegalArgumentException(
                    "freeIoa < occupiedIoa <= 1.0 관계가 성립해야 한다: "
                            + freeIoa + ", " + occupiedIoa);
        }
        if (confirmFrames < 1) {
            throw new IllegalArgumentException("confirmFrames 는 1 이상이어야 한다");
        }
    }

    /** 공실 임계값만 바꾼 사본. 주차장별 조정에 쓴다. */
    public OccupancyThresholds withOccupied(double value) {
        return new OccupancyThresholds(value, freeIoa, straddleIoa,
                confirmFrames, mergeAreaRatio);
    }
}
