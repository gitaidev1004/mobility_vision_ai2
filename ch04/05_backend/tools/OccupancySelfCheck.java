import com.visionai.parking.domain.occupancy.policy.OccupancyPolicy;
import com.visionai.parking.domain.occupancy.policy.OccupancyReading;
import com.visionai.parking.domain.occupancy.policy.OccupancyThresholds;
import com.visionai.parking.domain.occupancy.policy.SlotPolygon;
import com.visionai.parking.domain.occupancy.policy.SlotState;
import com.visionai.parking.domain.occupancy.policy.SlotStateTracker;

import java.util.List;
import java.util.Map;

/**
 * 점유 판정기 경계값 하네스.
 *
 * <p>스프링도 Gradle 도 필요 없다. JDK 만으로 몇 초 만에 돌므로, 임계값을
 * 한 칸 옮길 때마다 어디가 깨지는지 바로 확인할 수 있다.</p>
 *
 * <pre>
 * javac -encoding UTF-8 -d build/selfcheck \
 *     src/main/java/com/visionai/parking/domain/occupancy/policy/*.java \
 *     tools/OccupancySelfCheck.java
 * java -cp build/selfcheck OccupancySelfCheck
 * </pre>
 */
public final class OccupancySelfCheck {

    private static int passed;
    private static int failed;
    private static int index;

    /** 한 변 100 인 정사각형 주차면. 넓이 10,000. */
    private static final SlotPolygon SQUARE =
            SlotPolygon.of(0, 0, 100, 0, 100, 100, 0, 100);
    /** 카메라 시점 때문에 생기는 사다리꼴 주차면. 넓이 8,000. */
    private static final SlotPolygon TRAPEZOID =
            SlotPolygon.of(0, 100, 100, 100, 80, 0, 20, 0);
    /** 정사각형 면 바로 오른쪽에 붙은 옆 면. */
    private static final SlotPolygon RIGHT =
            SlotPolygon.of(100, 0, 200, 0, 200, 100, 100, 100);

    public static void main(String[] args) {
        OccupancyPolicy policy = new OccupancyPolicy();
        OccupancyThresholds limits = policy.thresholds();

        System.out.println("임계값  점유 >= " + limits.occupiedIoa()
                + " · 공실 <= " + limits.freeIoa()
                + " · 침범 >= " + limits.straddleIoa()
                + " · 병합 배수 " + limits.mergeAreaRatio()
                + " · 확정 프레임 " + limits.confirmFrames());
        System.out.println();

        section("기하 계산 — 넓이와 교집합");
        eq("정사각형 면 넓이", SQUARE.area(), 10000.0);
        eq("사다리꼴 면 넓이", TRAPEZOID.area(), 8000.0);
        eq("박스가 면을 완전히 덮음", SQUARE.intersectionArea(box(-50, -50, 150, 150)), 10000.0);
        eq("박스가 면 밖에 있음", SQUARE.intersectionArea(box(200, 200, 300, 300)), 0.0);
        eq("박스가 면 변에만 닿음", SQUARE.intersectionArea(box(100, 0, 200, 100)), 0.0);
        eq("사다리꼴 아래 절반", TRAPEZOID.intersectionArea(box(0, 0, 100, 50)), 3500.0);

        section("IoA 임계값 경계");
        state(policy, "IoA 0.000 완전 공실", SQUARE, box(200, 200, 300, 300), SlotState.FREE);
        state(policy, "IoA 0.200 공실 경계 정각", SQUARE, box(0, 0, 20, 100), SlotState.FREE);
        state(policy, "IoA 0.210 공실 경계 직후", SQUARE, box(0, 0, 21, 100), SlotState.UNCERTAIN);
        state(policy, "IoA 0.540 점유 경계 직전", SQUARE, box(0, 0, 54, 100), SlotState.UNCERTAIN);
        state(policy, "IoA 0.550 점유 경계 정각", SQUARE, box(0, 0, 55, 100), SlotState.OCCUPIED);
        state(policy, "IoA 0.560 점유 경계 직후", SQUARE, box(0, 0, 56, 100), SlotState.OCCUPIED);
        state(policy, "IoA 1.000 완전 점유", SQUARE, box(-50, -50, 150, 150), SlotState.OCCUPIED);
        state(policy, "사다리꼴 0.4375 보류", TRAPEZOID, box(0, 0, 100, 50), SlotState.UNCERTAIN);

        section("IoA 와 IoU 가 갈리는 지점");
        eq("큰 차 IoA(면 기준)", SQUARE.intersectionOverArea(box(-50, -50, 150, 150)), 1.0);
        eq("큰 차 IoU(합집합 기준)", SQUARE.intersectionOverUnion(box(-50, -50, 150, 150)), 0.25);
        eq("딱 맞는 차 IoA", SQUARE.intersectionOverArea(box(0, 0, 100, 100)), 1.0);
        eq("딱 맞는 차 IoU", SQUARE.intersectionOverUnion(box(0, 0, 100, 100)), 1.0);
        check("큰 차는 IoU 임계 0.55 를 못 넘는다",
                SQUARE.intersectionOverUnion(box(-50, -50, 150, 150)) < 0.55, true);
        check("큰 차도 IoA 임계 0.55 는 넘는다",
                SQUARE.intersectionOverArea(box(-50, -50, 150, 150)) >= 0.55, true);

        section("주차선에 걸친 차량");
        List<OccupancyReading> straddle = policy.evaluate(
                List.of("A-01", "A-02"), List.of(SQUARE, RIGHT),
                List.of(box(55, 0, 155, 100)));
        eq("왼쪽 면 원본 IoA", straddle.get(0).rawIoa(), 0.45);
        eq("오른쪽 면 원본 IoA", straddle.get(1).rawIoa(), 0.55);
        eq("덜 덮인 면은 조정 후 0", straddle.get(0).effectiveIoa(), 0.0);
        check("덜 덮인 면 상태", straddle.get(0).state(), SlotState.FREE);
        check("더 덮인 면 상태", straddle.get(1).state(), SlotState.OCCUPIED);
        check("양쪽에 침범 표시", straddle.get(0).straddling() && straddle.get(1).straddling(), true);
        check("침범 표시 문자열", straddle.get(0).label(), "STRADDLING");
        check("잔여 공간은 1면", policy.countFree(straddle), 1);

        section("붙어 선 두 대가 한 덩어리로 탐지된 경우");
        List<OccupancyReading> merged = policy.evaluate(
                List.of("A-01", "A-02"), List.of(SQUARE, RIGHT),
                List.of(box(0, 0, 200, 100)));
        check("박스가 면의 2.0배 → 병합으로 판정", merged.get(0).merged(), true);
        check("왼쪽 면 점유", merged.get(0).state(), SlotState.OCCUPIED);
        check("오른쪽 면 점유", merged.get(1).state(), SlotState.OCCUPIED);
        check("병합은 침범이 아니다", merged.get(0).straddling(), false);
        check("잔여 공간은 0면", policy.countFree(merged), 0);

        section("히스테리시스 — 연속 3프레임 확정");
        SlotStateTracker tracker = new SlotStateTracker(limits);
        check("1프레임 점유로는 안 바뀐다", feed(tracker, SlotState.OCCUPIED), SlotState.FREE);
        check("2프레임 점유로도 안 바뀐다", feed(tracker, SlotState.OCCUPIED), SlotState.FREE);
        check("3프레임 점유에서 확정", feed(tracker, SlotState.OCCUPIED), SlotState.OCCUPIED);
        check("보류 한 장은 상태를 되돌리지 못한다",
                feed(tracker, SlotState.UNCERTAIN), SlotState.OCCUPIED);
        check("공실 2프레임으로는 안 바뀐다", feed(tracker, SlotState.FREE), SlotState.OCCUPIED);
        check("보류가 끼면 연속이 끊긴다", feed(tracker, SlotState.UNCERTAIN), SlotState.OCCUPIED);
        check("다시 3프레임을 채워야 공실", feed(tracker, SlotState.FREE), SlotState.OCCUPIED);
        check("두 번째 공실 프레임", feed(tracker, SlotState.FREE), SlotState.OCCUPIED);
        check("세 번째 공실 프레임에서 확정", feed(tracker, SlotState.FREE), SlotState.FREE);
        check("확정 변경 횟수", tracker.changeCount(), 2);

        section("잘못된 설정은 바로 거부한다");
        rejects("공실 임계가 점유 임계보다 큼",
                () -> new OccupancyThresholds(0.30, 0.50, 0.35, 3, 1.35));
        rejects("확정 프레임 0", () -> new OccupancyThresholds(0.55, 0.20, 0.35, 0, 1.35));
        rejects("정점 두 개짜리 면", () -> SlotPolygon.of(0, 0, 10, 10));

        System.out.println();
        System.out.printf("총 %d건 중 성공 %d건, 실패 %d건%n",
                passed + failed, passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static SlotState feed(SlotStateTracker tracker, SlotState state) {
        Map<String, SlotState> result = tracker.feed(List.of(
                new OccupancyReading("A-01", state, 0.0, 0.0, false, false, -1)));
        return result.get("A-01");
    }

    private static SlotPolygon.Box box(double x1, double y1, double x2, double y2) {
        return new SlotPolygon.Box(x1, y1, x2, y2);
    }

    private static void section(String title) {
        System.out.println("── " + title + " "
                + "─".repeat(Math.max(0, 52 - title.length())));
    }

    private static void state(OccupancyPolicy policy, String name,
                              SlotPolygon slot, SlotPolygon.Box box,
                              SlotState expected) {
        double ioa = slot.intersectionOverArea(box);
        report(name + String.format(" (IoA %.3f)", ioa),
                expected.name(), policy.classify(ioa).name());
    }

    private static void eq(String name, double actual, double expected) {
        report(name, trim(expected), trim(actual));
    }

    private static void check(String name, Object actual, Object expected) {
        report(name, String.valueOf(expected), String.valueOf(actual));
    }

    private static void rejects(String name, Runnable action) {
        String actual;
        try {
            action.run();
            actual = "통과됨";
        } catch (IllegalArgumentException expected) {
            actual = "거부됨";
        }
        report(name, "거부됨", actual);
    }

    private static void report(String name, String expected, String actual) {
        index++;
        boolean ok = expected.equals(actual);
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        System.out.printf("[%2d] %-38s 기대 %-12s 결과 %-12s %s%n",
                index, name, expected, actual, ok ? "PASS" : "FAIL");
    }

    private static String trim(double value) {
        return value == Math.rint(value)
                ? String.valueOf((long) value) : String.format("%.4f", value);
    }

    private OccupancySelfCheck() {
    }
}
