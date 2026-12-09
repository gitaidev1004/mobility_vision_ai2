package com.visionai.parking.domain.occupancy;

import com.visionai.parking.domain.occupancy.policy.OccupancyPolicy;
import com.visionai.parking.domain.occupancy.policy.OccupancyReading;
import com.visionai.parking.domain.occupancy.policy.OccupancyThresholds;
import com.visionai.parking.domain.occupancy.policy.SlotPolygon;
import com.visionai.parking.domain.occupancy.policy.SlotState;
import com.visionai.parking.domain.occupancy.policy.SlotStateTracker;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 점유 판정 규칙 단위 시험.
 *
 * <p>스프링 컨텍스트를 올리지 않는다. {@code @SpringBootTest} 를 붙이면 이
 * 시험 하나에 수 초가 걸리고, 임계값을 한 칸 옮겨 볼 엄두가 나지 않는다.
 * 규칙을 프레임워크에서 떼어 둔 값어치가 여기서 나온다.</p>
 */
class OccupancyPolicyTest {

    private static final SlotPolygon SQUARE =
            SlotPolygon.of(0, 0, 100, 0, 100, 100, 0, 100);
    private static final SlotPolygon RIGHT =
            SlotPolygon.of(100, 0, 200, 0, 200, 100, 100, 100);
    private static final SlotPolygon TRAPEZOID =
            SlotPolygon.of(0, 100, 100, 100, 80, 0, 20, 0);

    private final OccupancyPolicy policy = new OccupancyPolicy();

    private static SlotPolygon.Box box(double x1, double y1,
                                       double x2, double y2) {
        return new SlotPolygon.Box(x1, y1, x2, y2);
    }

    @Test
    @DisplayName("카메라 시점 때문에 주차면은 사다리꼴이 된다")
    void trapezoidArea() {
        assertThat(SQUARE.area()).isEqualTo(10_000.0);
        assertThat(TRAPEZOID.area()).isEqualTo(8_000.0);
    }

    @ParameterizedTest(name = "IoA {4} → {5}")
    @CsvSource({
            "200, 200, 300, 300, 0.00, FREE",
            "  0,   0,  20, 100, 0.20, FREE",
            "  0,   0,  21, 100, 0.21, UNCERTAIN",
            "  0,   0,  54, 100, 0.54, UNCERTAIN",
            "  0,   0,  55, 100, 0.55, OCCUPIED",
            "-50, -50, 150, 150, 1.00, OCCUPIED",
    })
    @DisplayName("임계값 정각에서 판정이 흔들리지 않는다")
    void classifyBoundaries(double x1, double y1, double x2, double y2,
                            double expectedIoa, SlotState expectedState) {
        double ioa = SQUARE.intersectionOverArea(box(x1, y1, x2, y2));
        // 이분법으로 교점을 구하던 처음 구현은 0.55 를 0.5499999 로 돌려줘
        // 점유가 보류로 뒤집혔다. 축에 평행한 경계는 정확히 풀어야 한다.
        assertThat(ioa).isEqualTo(expectedIoa);
        assertThat(policy.classify(ioa)).isEqualTo(expectedState);
    }

    @Test
    @DisplayName("큰 차가 작은 면을 덮으면 IoU 가 오히려 떨어진다")
    void ioaBeatsIouForLargeVehicles() {
        SlotPolygon.Box van = box(-50, -50, 150, 150);
        assertThat(SQUARE.intersectionOverArea(van)).isEqualTo(1.00);
        assertThat(SQUARE.intersectionOverUnion(van)).isEqualTo(0.25);
        // 같은 임계값 0.55 를 쓰면 IoU 는 이 차를 통째로 놓친다.
        assertThat(SQUARE.intersectionOverUnion(van)).isLessThan(0.55);
    }

    @Test
    @DisplayName("선에 걸친 차는 더 많이 덮은 면만 점유로 잡는다")
    void straddlingOccupiesOnlyOne() {
        List<OccupancyReading> readings = policy.evaluate(
                List.of("A-01", "A-02"), List.of(SQUARE, RIGHT),
                List.of(box(55, 0, 155, 100)));

        assertThat(readings.get(0).state()).isEqualTo(SlotState.FREE);
        assertThat(readings.get(1).state()).isEqualTo(SlotState.OCCUPIED);
        assertThat(readings).allMatch(OccupancyReading::straddling);
        assertThat(readings.get(0).label()).isEqualTo("STRADDLING");
        // 양쪽을 점유로 잡으면 잔여 공간이 실제보다 한 면 적게 나온다.
        assertThat(policy.countFree(readings)).isEqualTo(1);
    }

    @Test
    @DisplayName("붙어 선 두 대가 한 덩어리로 잡히면 두 면 모두 점유다")
    void mergedDetectionKeepsBothOccupied() {
        List<OccupancyReading> readings = policy.evaluate(
                List.of("A-01", "A-02"), List.of(SQUARE, RIGHT),
                List.of(box(0, 0, 200, 100)));

        assertThat(readings).allMatch(r -> r.state() == SlotState.OCCUPIED);
        assertThat(readings).allMatch(OccupancyReading::merged);
        assertThat(readings).noneMatch(OccupancyReading::straddling);
        assertThat(policy.countFree(readings)).isZero();
    }

    @Test
    @DisplayName("연속 3프레임이 같아야 확정 상태가 바뀐다")
    void hysteresisNeedsThreeFrames() {
        SlotStateTracker tracker = new SlotStateTracker(3);
        assertThat(feed(tracker, SlotState.OCCUPIED)).isEqualTo(SlotState.FREE);
        assertThat(feed(tracker, SlotState.OCCUPIED)).isEqualTo(SlotState.FREE);
        assertThat(feed(tracker, SlotState.OCCUPIED)).isEqualTo(SlotState.OCCUPIED);
        assertThat(tracker.changeCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("보류 한 장은 직전 확정 상태를 되돌리지 못한다")
    void uncertainDoesNotReset() {
        SlotStateTracker tracker = new SlotStateTracker(3);
        for (int i = 0; i < 3; i++) {
            feed(tracker, SlotState.OCCUPIED);
        }
        assertThat(feed(tracker, SlotState.UNCERTAIN))
                .isEqualTo(SlotState.OCCUPIED);
        // 보류가 끼면 연속이 끊겨 공실 확정이 처음부터 다시 시작된다.
        assertThat(feed(tracker, SlotState.FREE)).isEqualTo(SlotState.OCCUPIED);
    }

    @Test
    @DisplayName("잘못된 임계값은 만들어지는 순간 거부된다")
    void invalidThresholds() {
        assertThatThrownBy(() ->
                new OccupancyThresholds(0.30, 0.50, 0.35, 3, 1.35))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() ->
                new OccupancyThresholds(0.55, 0.20, 0.35, 0, 1.35))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SlotPolygon.of(0, 0, 10, 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private SlotState feed(SlotStateTracker tracker, SlotState state) {
        Map<String, SlotState> result = tracker.feed(List.of(
                new OccupancyReading("A-01", state, 0.0, 0.0,
                        false, false, -1)));
        return result.get("A-01");
    }
}
