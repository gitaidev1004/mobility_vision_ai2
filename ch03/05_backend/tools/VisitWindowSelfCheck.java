import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import com.visionai.parking.domain.visit.policy.VisitWindowPolicy;
import com.visionai.parking.domain.visit.policy.VisitWindowRules;
import com.visionai.parking.domain.visit.policy.WindowDecision;
import com.visionai.parking.domain.visit.policy.WindowVerdict;

/**
 * 방문 허용 시간 규칙을 JDK 만으로 점검하는 자체 검사 하네스.
 *
 * <p>Gradle 과 스프링 컨텍스트 없이 돌아가므로, 유예 시간을 한 번 바꿀 때마다
 * 몇 초 안에 모든 경계값을 다시 확인할 수 있다. 경계값은 '유예 정각'과
 * '유예 1초 초과'를 짝으로 넣었다. 실제로 민원이 생기는 자리가 거기다.</p>
 *
 * <pre>
 * javac -encoding UTF-8 -d build/selfcheck \
 *     src/main/java/com/visionai/parking/domain/visit/policy/*.java \
 *     tools/VisitWindowSelfCheck.java
 * java -cp build/selfcheck VisitWindowSelfCheck
 * </pre>
 */
public final class VisitWindowSelfCheck {

    /** 기준 예약: 2026-03-12 14:00 ~ 18:00 (KST) */
    private static final ZoneOffset KST = ZoneOffset.ofHours(9);
    private static final OffsetDateTime FROM =
            OffsetDateTime.of(2026, 3, 12, 14, 0, 0, 0, KST);
    private static final OffsetDateTime TO =
            OffsetDateTime.of(2026, 3, 12, 18, 0, 0, 0, KST);
    private static final OffsetDateTime NOW =
            OffsetDateTime.of(2026, 3, 12, 10, 0, 0, 0, KST);

    private static final VisitWindowPolicy POLICY =
            new VisitWindowPolicy(VisitWindowRules.DEFAULT);

    private static int index;
    private static int passed;
    private static int failed;

    private VisitWindowSelfCheck() {
    }

    public static void main(String[] args) {
        System.out.println("예약 구간 2026-03-12 14:00 ~ 18:00 (+09:00), 유예 30분");
        System.out.println("[입차 판정]");
        entry("유예 시작 1초 전 13:29:59", at(13, 29, 59), WindowVerdict.OUT_OF_WINDOW);
        entry("유예 시작 정각 13:30:00", at(13, 30, 0), WindowVerdict.EARLY);
        entry("유예 안 13:45:00", at(13, 45, 0), WindowVerdict.EARLY);
        entry("시작 1초 전 13:59:59", at(13, 59, 59), WindowVerdict.EARLY);
        entry("시작 정각 14:00:00", at(14, 0, 0), WindowVerdict.ON_TIME);
        entry("구간 중간 16:00:00", at(16, 0, 0), WindowVerdict.ON_TIME);
        entry("종료 정각 18:00:00", at(18, 0, 0), WindowVerdict.ON_TIME);
        entry("종료 1초 뒤 18:00:01", at(18, 0, 1), WindowVerdict.LATE);
        entry("유예 안 18:20:00", at(18, 20, 0), WindowVerdict.LATE);
        entry("유예 종료 정각 18:30:00", at(18, 30, 0), WindowVerdict.LATE);
        entry("유예 1초 초과 18:30:01", at(18, 30, 1), WindowVerdict.OUT_OF_WINDOW);
        entry("세 시간 지각 21:00:00", at(21, 0, 0), WindowVerdict.OUT_OF_WINDOW);
        entry("전날 밤 입차", FROM.minusHours(14), WindowVerdict.OUT_OF_WINDOW);
        entry("예약 없음(null)", null, WindowVerdict.NO_RESERVATION);

        System.out.println();
        System.out.println("[출차·체류 판정] 체류 상한 360분");
        exit("2시간 체류 14:00->16:00", at(14, 0, 0), at(16, 0, 0),
                WindowVerdict.ON_TIME);
        exit("종료 정각 출차 14:00->18:00", at(14, 0, 0), at(18, 0, 0),
                WindowVerdict.ON_TIME);
        exit("유예 안 출차 14:00->18:30", at(14, 0, 0), at(18, 30, 0),
                WindowVerdict.ON_TIME);
        exit("유예 1초 초과 14:00->18:30:01", at(14, 0, 0), at(18, 30, 1),
                WindowVerdict.OVERSTAY);
        exit("상한 정각 13:30->19:30", at(13, 30, 0), at(19, 30, 0),
                WindowVerdict.OVERSTAY);
        exit("상한 1초 초과 12:00->18:00:01", at(12, 0, 0), at(18, 0, 1),
                WindowVerdict.OVERSTAY);
        exit("출차가 입차보다 앞", at(16, 0, 0), at(15, 0, 0),
                WindowVerdict.OUT_OF_WINDOW);
        exit("출차 시각 없음", at(14, 0, 0), null, WindowVerdict.NO_RESERVATION);

        System.out.println();
        System.out.println("[예약 구간 검증]");
        window("정상 4시간 구간", FROM, TO, null);
        window("종료가 시작과 같음", FROM, FROM,
                "방문 종료 시각이 시작 시각보다 뒤여야 한다");
        window("종료가 시작보다 앞", TO, FROM,
                "방문 종료 시각이 시작 시각보다 뒤여야 한다");
        window("구간 13시간", FROM, FROM.plusHours(13),
                "한 건의 방문 구간은 12시간을 넘을 수 없다(요청 13시간)");
        window("구간 정확히 12시간", FROM, FROM.plusHours(12), null);
        window("이미 지난 예약", NOW.minusHours(5), NOW.minusHours(4),
                "이미 지난 시각으로는 예약할 수 없다");

        System.out.println();
        System.out.println("[유예 0분 단지]");
        VisitWindowPolicy strict =
                new VisitWindowPolicy(VisitWindowRules.DEFAULT.withGrace(0));
        report("시작 1초 전 13:59:59",
                strict.judgeEntry(FROM, TO, at(13, 59, 59)).verdict(),
                WindowVerdict.OUT_OF_WINDOW);
        report("시작 정각 14:00:00",
                strict.judgeEntry(FROM, TO, at(14, 0, 0)).verdict(),
                WindowVerdict.ON_TIME);
        report("종료 1초 뒤 18:00:01",
                strict.judgeEntry(FROM, TO, at(18, 0, 1)).verdict(),
                WindowVerdict.OUT_OF_WINDOW);

        System.out.println();
        System.out.println("----------------------------------------------------------");
        System.out.printf("총 %d건 중 성공 %d건, 실패 %d건%n", index, passed, failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static OffsetDateTime at(int hour, int minute, int second) {
        return OffsetDateTime.of(2026, 3, 12, hour, minute, second, 0, KST);
    }

    private static void entry(String label, OffsetDateTime enteredAt,
                              WindowVerdict expected) {
        WindowDecision decision = POLICY.judgeEntry(FROM, TO, enteredAt);
        report(label, decision.verdict(), expected, decision.offsetMinutes());
    }

    private static void exit(String label, OffsetDateTime enteredAt,
                             OffsetDateTime exitedAt, WindowVerdict expected) {
        WindowDecision decision = POLICY.judgeExit(TO, enteredAt, exitedAt);
        report(label, decision.verdict(), expected, decision.offsetMinutes());
    }

    private static void window(String label, OffsetDateTime from,
                               OffsetDateTime to, String expected) {
        String actual = POLICY.validateWindow(from, to, NOW);
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        tally(ok);
        System.out.printf("[%2d] %-26s 기대 %-14s 결과 %-14s %s%n", index, label,
                expected == null ? "통과" : "거절", actual == null ? "통과" : "거절",
                ok ? "PASS" : "FAIL  (" + actual + ")");
    }

    private static void report(String label, WindowVerdict actual,
                               WindowVerdict expected) {
        report(label, actual, expected, 0);
    }

    private static void report(String label, WindowVerdict actual,
                               WindowVerdict expected, long offset) {
        boolean ok = actual == expected;
        tally(ok);
        System.out.printf("[%2d] %-26s 기대 %-14s 결과 %-14s %+5d분  %s%n",
                index, label, expected, actual, offset,
                ok ? "PASS" : "FAIL");
    }

    private static void tally(boolean ok) {
        index++;
        if (ok) {
            passed++;
        } else {
            failed++;
        }
    }
}
