import com.visionai.parking.domain.charging.occupancy.ChargerKind;
import com.visionai.parking.domain.charging.occupancy.OverstayDecision;
import com.visionai.parking.domain.charging.occupancy.OverstayPolicy;
import com.visionai.parking.domain.charging.occupancy.OverstayPolicyTable;
import com.visionai.parking.domain.charging.occupancy.OverstayRequest;
import com.visionai.parking.domain.charging.occupancy.OverstayVerdict;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 장기 점유 판정기 경계값 하네스.
 *
 * <p>스프링도 Gradle 도 없이 JDK 만으로 돌린다.</p>
 *
 * <pre>
 * javac -encoding UTF-8 -d build/selfcheck \
 *     src/main/java/com/visionai/parking/domain/charging/occupancy/*.java \
 *     tools/OverstaySelfCheck.java
 * java -cp build/selfcheck OverstaySelfCheck
 * </pre>
 *
 * <p>경계값을 고를 때 두 가지를 노렸다. 하나는 허용 체류 시간의 정각과
 * 1초 전후, 다른 하나는 데이터가 없거나 어긋날 때의 분기다. 두 번째 쪽이
 * 전체의 절반을 차지하는데, 실제로 운영에서 터지는 것이 거의 그쪽이기
 * 때문이다.</p>
 */
public final class OverstaySelfCheck {

    /** 모든 시각 계산의 기준. 고정해 두면 출력이 매번 같다. */
    private static final OffsetDateTime BASE =
            OffsetDateTime.parse("2026-05-14T10:00:00+09:00");

    private record Case(String name, OverstayRequest request,
                        OverstayVerdict expectVerdict, int expectFee) {
    }

    public static void main(String[] args) {
        OverstayPolicy policy = OverstayPolicy.withDefaults();
        OverstayPolicyTable table = policy.table();

        System.out.printf("정책: 급속 %d분 · 완속 %d분 · 누락임계 %d초 · "
                        + "출차판정 %d초 · 절사 %d원%n",
                table.fastGraceMinutes(), table.slowGraceMinutes(),
                table.dataGapLimitSec(), table.departureGapSec(),
                table.truncateUnit());
        System.out.println("-".repeat(96));

        List<Case> cases = cases();
        int pass = 0;
        int index = 0;
        for (Case item : cases) {
            index++;
            OverstayDecision got = policy.judge(item.request());
            boolean ok = got.verdict() == item.expectVerdict()
                    && got.feeAmount() == item.expectFee();
            if (ok) {
                pass++;
            }
            System.out.printf("[%2d] %s 기대 %-9s %7d  결과 %-9s %7d  %s%n",
                    index, pad(item.name(), 38),
                    item.expectVerdict(), item.expectFee(),
                    got.verdict(), got.feeAmount(), ok ? "PASS" : "FAIL");
            if (!ok) {
                System.out.printf("     사유: %s%n", got.reason());
            }
        }
        System.out.println("-".repeat(96));
        System.out.printf("총 %d건 중 성공 %d건, 실패 %d건%n",
                cases.size(), pass, cases.size() - pass);

        System.out.println();
        System.out.println("판정 사유 예시 (실제 화면과 로그에 그대로 나간다)");
        for (int pick : new int[]{6, 13, 14, 19, 22, 23}) {
            Case item = cases.get(pick - 1);
            System.out.printf("  [%2d] %s%n", pick,
                    policy.judge(item.request()).summary());
        }

        if (pass != cases.size()) {
            System.exit(1);
        }
    }

    private static List<Case> cases() {
        List<Case> out = new ArrayList<>();

        // ── 정상 경로와 허용 체류 경계 ────────────────────────────────
        out.add(new Case("급속 충전 중(종료시각 없음)",
                req(ChargerKind.FAST, null, 0, 0, 0, false, false),
                OverstayVerdict.NONE, 0));
        out.add(new Case("급속 완료 직후 0분",
                req(ChargerKind.FAST, 0, 0, 0, 0, false, false),
                OverstayVerdict.GRACE, 0));
        out.add(new Case("급속 완료 후 14분",
                req(ChargerKind.FAST, 0, 840, 840, 0, false, false),
                OverstayVerdict.GRACE, 0));
        out.add(new Case("급속 허용 정각 15분",
                req(ChargerKind.FAST, 0, 900, 900, 0, false, false),
                OverstayVerdict.GRACE, 0));
        out.add(new Case("급속 15분 59초(내림 확인)",
                req(ChargerKind.FAST, 0, 959, 959, 0, false, false),
                OverstayVerdict.GRACE, 0));
        out.add(new Case("급속 16분 초과 1분",
                req(ChargerKind.FAST, 0, 960, 960, 0, false, false),
                OverstayVerdict.CANDIDATE, 5300));
        out.add(new Case("급속 16분 + 등록차 감액",
                req(ChargerKind.FAST, 0, 960, 960, 0, false, true),
                OverstayVerdict.CANDIDATE, 4500));
        out.add(new Case("급속 20분 초과 5분",
                req(ChargerKind.FAST, 0, 1200, 1200, 0, false, false),
                OverstayVerdict.CANDIDATE, 6500));
        out.add(new Case("급속 20분 + 관리자 확인",
                req(ChargerKind.FAST, 0, 1200, 1200, 0, true, false),
                OverstayVerdict.CONFIRMED, 6500));
        out.add(new Case("급속 20분 + 확인 + 등록차",
                req(ChargerKind.FAST, 0, 1200, 1200, 0, true, true),
                OverstayVerdict.CONFIRMED, 5520));

        // ── 완속은 기준이 네 배 느슨하다 ──────────────────────────────
        out.add(new Case("완속 충전 중",
                req(ChargerKind.SLOW, null, 0, 0, 0, false, false),
                OverstayVerdict.NONE, 0));
        out.add(new Case("완속 완료 후 59분",
                req(ChargerKind.SLOW, 0, 3540, 3540, 0, false, false),
                OverstayVerdict.GRACE, 0));
        out.add(new Case("완속 허용 정각 60분",
                req(ChargerKind.SLOW, 0, 3600, 3600, 0, false, false),
                OverstayVerdict.GRACE, 0));
        out.add(new Case("완속 61분 초과 1분",
                req(ChargerKind.SLOW, 0, 3660, 3660, 0, false, false),
                OverstayVerdict.CANDIDATE, 2100));
        out.add(new Case("완속 61분 + 등록차(절사 발생)",
                req(ChargerKind.SLOW, 0, 3660, 3660, 0, false, true),
                OverstayVerdict.CANDIDATE, 1780));
        out.add(new Case("급속 기준을 완속에 쓰면 안 되는 예",
                req(ChargerKind.SLOW, 0, 1200, 1200, 0, false, false),
                OverstayVerdict.GRACE, 0));

        // ── 데이터 누락: UNKNOWN 분기 ────────────────────────────────
        out.add(new Case("누락 601초(임계 초과)",
                req(ChargerKind.FAST, 0, 1200, 1200, 601, false, false),
                OverstayVerdict.UNKNOWN, 0));
        out.add(new Case("누락 600초 정각(통과)",
                req(ChargerKind.FAST, 0, 1200, 1200, 600, false, false),
                OverstayVerdict.CANDIDATE, 6500));
        out.add(new Case("누락 + 충전중이어도 UNKNOWN 우선",
                req(ChargerKind.FAST, null, 0, 0, 900, false, false),
                OverstayVerdict.UNKNOWN, 0));
        out.add(new Case("카메라 관측 없음",
                reqNoSeen(ChargerKind.FAST, 0, 1200, 0),
                OverstayVerdict.UNKNOWN, 0));
        out.add(new Case("관측 없음 + 종료시각 없음",
                reqNoSeen(ChargerKind.FAST, null, 0, 0),
                OverstayVerdict.UNKNOWN, 0));
        out.add(new Case("시각 역전(관측이 종료보다 이름)",
                req(ChargerKind.FAST, 600, 300, 600, 0, false, false),
                OverstayVerdict.UNKNOWN, 0));

        // ── 출차 추정 ───────────────────────────────────────────────
        out.add(new Case("미관측 240초 → 출차",
                req(ChargerKind.FAST, 0, 600, 840, 0, false, false),
                OverstayVerdict.NONE, 0));
        out.add(new Case("미관측 180초 정각(아직 있음)",
                req(ChargerKind.FAST, 0, 600, 780, 0, false, false),
                OverstayVerdict.GRACE, 0));
        out.add(new Case("초과했지만 이미 떠난 차",
                req(ChargerKind.FAST, 0, 1800, 2400, 0, false, false),
                OverstayVerdict.NONE, 0));

        // ── 금액 상한 ───────────────────────────────────────────────
        out.add(new Case("급속 10시간 → 상한 적용",
                req(ChargerKind.FAST, 0, 36000, 36000, 0, false, false),
                OverstayVerdict.CANDIDATE, 100000));
        out.add(new Case("급속 10시간 + 등록차 상한 감액",
                req(ChargerKind.FAST, 0, 36000, 36000, 0, false, true),
                OverstayVerdict.CANDIDATE, 85000));
        out.add(new Case("완속 20시간 → 상한 적용",
                req(ChargerKind.SLOW, 0, 72000, 72000, 0, true, false),
                OverstayVerdict.CONFIRMED, 100000));

        return out;
    }

    // ------------------------------------------------------------ 보조
    /**
     * 한글을 두 칸으로 세어 폭을 맞춘다.
     *
     * <p>{@code %-34s} 로는 표가 맞지 않는다. 한글 한 자가 문자 수로는 1 이지만
     * 고정폭 글꼴에서는 두 칸을 먹기 때문이다. 터미널 출력을 교재에 그대로
     * 옮기려면 이 계산을 직접 해 주어야 한다.</p>
     */
    private static String pad(String text, int columns) {
        int width = 0;
        for (int index = 0; index < text.length(); index++) {
            width += text.charAt(index) < 0x1100 ? 1 : 2;
        }
        return text + " ".repeat(Math.max(1, columns - width));
    }

    /** 초 단위 오프셋으로 입력을 만든다. endedSec 이 null 이면 충전 중이다. */
    private static OverstayRequest req(ChargerKind kind, Integer endedSec,
                                       int seenSec, int nowSec, int gapSec,
                                       boolean confirmed, boolean registered) {
        return new OverstayRequest(kind,
                endedSec == null ? null : BASE.plusSeconds(endedSec),
                BASE.plusSeconds(seenSec),
                BASE.plusSeconds(nowSec),
                gapSec, confirmed, registered);
    }

    /** 카메라 관측이 전혀 없는 입력. */
    private static OverstayRequest reqNoSeen(ChargerKind kind, Integer endedSec,
                                             int nowSec, int gapSec) {
        return new OverstayRequest(kind,
                endedSec == null ? null : BASE.plusSeconds(endedSec),
                null, BASE.plusSeconds(nowSec), gapSec, false, false);
    }
}
