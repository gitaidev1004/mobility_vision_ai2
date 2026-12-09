import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import com.visionai.parking.domain.parking.fee.AppliedDiscount;
import com.visionai.parking.domain.parking.fee.FeeBreakdown;
import com.visionai.parking.domain.parking.fee.FeePolicy;
import com.visionai.parking.domain.parking.fee.ParkingFeeCalculator;

/**
 * 요금 계산기 경계값 자체 점검 하네스.
 *
 * <p>스프링도 Gradle 도 JUnit 도 쓰지 않는다. JDK 만 있으면 아래 두 줄로
 * 전체 경계값을 돌릴 수 있다.</p>
 *
 * <pre>
 * javac -encoding UTF-8 -d build/selfcheck \
 *     src/main/java/com/visionai/parking/domain/parking/fee/*.java tools/FeeSelfCheck.java
 * java -cp build/selfcheck FeeSelfCheck
 * </pre>
 *
 * <p>이렇게 해 두는 이유는 반복 속도 때문이다. 요금 정책은 운영 중에도
 * 계속 바뀌는데, 값 하나를 고칠 때마다 스프링 컨텍스트를 올렸다 내리면
 * 한 번에 수십 초가 걸린다. 순수 자바로 떼어 두면 1초 안에 전부 돌아간다.</p>
 */
public final class FeeSelfCheck {

    /** 기준 정책: 30분 1,000원 / 10분당 500원 / 일 상한 20,000원 / 무료 10분. */
    private static final FeePolicy P = FeePolicy.standard();

    /** 무료 시간이 없는 정책. 무료 시간의 효과를 분리해 보기 위해 둔다. */
    private static final FeePolicy NO_FREE = new FeePolicy(30, 1000, 10, 500, 20000, 0);

    private static final OffsetDateTime BASE =
            OffsetDateTime.of(2026, 3, 14, 9, 0, 0, 0, ZoneOffset.ofHours(9));

    private static final List<Case> CASES = new ArrayList<>();
    private static int passed = 0;
    private static int failed = 0;

    record Case(String name, long seconds, FeePolicy policy,
                List<AppliedDiscount> discounts, boolean pass, long expected) {
    }

    private static void add(String name, long seconds, long expected) {
        CASES.add(new Case(name, seconds, P, List.of(), false, expected));
    }

    private static void add(String name, long seconds, FeePolicy policy,
                            List<AppliedDiscount> discounts, boolean pass,
                            long expected) {
        CASES.add(new Case(name, seconds, policy, discounts, pass, expected));
    }

    private static void build() {
        // ---- 무료 시간 경계 ----
        add("무료시간 이내 9분", 9 * 60, 0);
        add("무료시간 정각 10분", 10 * 60, 0);
        add("무료시간 1초 초과", 10 * 60 + 1, 1000);

        // ---- 기본 시간 경계(무료 10분 + 기본 30분 = 40분) ----
        add("기본시간 정각 40분", 40 * 60, 1000);
        add("기본시간 1초 초과", 40 * 60 + 1, 1500);
        add("추가단위 정각 50분", 50 * 60, 1500);
        add("추가단위 1분 초과 51분", 51 * 60, 2000);
        add("1시간 주차", 60 * 60, 2000);
        add("2시간 주차", 120 * 60, 5000);

        // ---- 일 상한 경계 ----
        add("일상한 직전 410분", 410 * 60, 19500);
        add("일상한 도달 411분", 411 * 60, 20000);
        add("일상한 초과 600분", 600 * 60, 20000);
        add("24시간 정각", 1440 * 60, 20000);
        add("25시간(상한+50분)", 1500 * 60, 22000);
        add("48시간 정각", 2880 * 60, 40000);
        add("49시간", 2940 * 60, 42000);

        // ---- 정기권 ----
        add("정기권 2시간", 120 * 60, P, List.of(), true, 0);
        add("정기권 49시간", 2940 * 60, P, List.of(), true, 0);

        // ---- 할인 ----
        add("정률 10% (2시간)", 120 * 60, P,
                List.of(AppliedDiscount.rate("D10", "제휴 10%", 10)), false, 4500);
        add("정액 2000원 (2시간)", 120 * 60, P,
                List.of(AppliedDiscount.amount("D2000", "방문 2천원", 2000)), false, 3000);
        add("정액이 총액 초과", 120 * 60, P,
                List.of(AppliedDiscount.amount("DBIG", "과다 할인", 10000)), false, 0);
        add("무료시간 60분 추가 (40분)", 40 * 60, P,
                List.of(AppliedDiscount.freeMinutes("DF60", "방문 1시간", 60)), false, 0);
        add("정률+정액 중복 (2시간)", 120 * 60, P,
                List.of(AppliedDiscount.rate("D10", "제휴 10%", 10),
                        AppliedDiscount.amount("D1000", "쿠폰 천원", 1000)), false, 3500);
        add("정률 100%", 120 * 60, P,
                List.of(AppliedDiscount.rate("D100", "전액 할인", 100)), false, 0);

        // ---- 10원 절사 ----
        add("10원 절사 (50분 7%)", 50 * 60, P,
                List.of(AppliedDiscount.rate("D7", "제휴 7%", 7)), false, 1390);

        // ---- 비정상 입력 ----
        add("출차=입차 (0분)", 0, 0);
        add("출차가 입차보다 빠름", -600, 0);
        add("무료시간 없는 정책 1초", 1, NO_FREE, List.of(), false, 1000);
    }

    private static void run(Case item, int index) {
        OffsetDateTime exitAt = BASE.plusSeconds(item.seconds());
        FeeBreakdown result = ParkingFeeCalculator.calculate(
                BASE, exitAt, item.policy(), item.discounts(), item.pass());
        boolean ok = result.finalAmount() == item.expected();
        if (ok) {
            passed++;
        } else {
            failed++;
        }
        System.out.printf("[%2d] %-26s 기대 %8d  결과 %8d  %s%n",
                index, item.name(), item.expected(), result.finalAmount(),
                ok ? "PASS" : "FAIL");
    }

    public static void main(String[] args) {
        build();
        System.out.println("요금 정책 : 기본 " + P.baseMinutes() + "분 " + P.baseFee()
                + "원 / 추가 " + P.unitMinutes() + "분 " + P.unitFee()
                + "원 / 일상한 " + P.dailyCap() + "원 / 무료 " + P.freeMinutes() + "분");
        System.out.println("-".repeat(66));

        for (int index = 0; index < CASES.size(); index++) {
            run(CASES.get(index), index + 1);
        }

        System.out.println("-".repeat(66));
        System.out.printf("총 %d건 중 성공 %d건, 실패 %d건%n",
                CASES.size(), passed, failed);

        // 장기 주차의 하루별 내역을 한 번 찍어 둔다. 상한이 하루마다 따로
        // 걸리는지 눈으로 확인하는 용도다.
        FeeBreakdown long49 = ParkingFeeCalculator.calculate(
                BASE, BASE.plusHours(49), P);
        System.out.println("\n49시간 주차 내역 : " + long49.summary());
        System.out.println("하루별 금액 : "
                + ParkingFeeCalculator.dailyAmounts(long49.chargeableMinutes(), P));

        if (failed > 0) {
            System.exit(1);
        }
    }
}
