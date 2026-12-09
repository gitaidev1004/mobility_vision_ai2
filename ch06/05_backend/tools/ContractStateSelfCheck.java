import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import com.visionai.parking.domain.rental.contract.ContractStateException;
import com.visionai.parking.domain.rental.contract.ContractStatus;
import com.visionai.parking.domain.rental.contract.ContractTimeline;

/**
 * 계약 상태 기계와 시각 규칙의 자기 검증 하네스.
 *
 * <p>5개 상태 × 4개 행위 = 20칸의 전이 표를 전부 확인한다. 전이 표를 눈으로만
 * 확인하면 "반납된 계약을 다시 반납"처럼 실제로 자주 들어오는 요청을 빠뜨린다.</p>
 */
public final class ContractStateSelfCheck {

    private static int pass;
    private static int fail;

    public static void main(String[] args) {
        System.out.println("── 전이 표 (행: 현재 상태, 열: 행위) ──────────────────────");
        System.out.printf("%-12s %-12s %-12s %-12s %-12s%n",
                "현재", "pickUp", "giveBack", "close", "cancel");
        for (ContractStatus status : ContractStatus.values()) {
            System.out.printf("%-12s %-12s %-12s %-12s %-12s%n", status,
                    tryStep(status, "pickUp"), tryStep(status, "giveBack"),
                    tryStep(status, "close"), tryStep(status, "cancel"));
        }

        System.out.println();
        System.out.println("── 전이 기대값 검증 ──────────────────────────────────────");
        ok("예약 → 인수", ContractStatus.RESERVED.pickUp() == ContractStatus.PICKED_UP);
        ok("인수 → 반납", ContractStatus.PICKED_UP.giveBack() == ContractStatus.RETURNED);
        ok("반납 → 종료", ContractStatus.RETURNED.close() == ContractStatus.CLOSED);
        ok("예약 → 취소", ContractStatus.RESERVED.cancel() == ContractStatus.CANCELLED);
        rejected("중복 인수", "ALREADY_PICKED_UP", () -> ContractStatus.PICKED_UP.pickUp());
        rejected("반납 후 인수", "ALREADY_PICKED_UP", () -> ContractStatus.RETURNED.pickUp());
        rejected("인수 전 반납", "NOT_PICKED_UP_YET", () -> ContractStatus.RESERVED.giveBack());
        rejected("중복 반납", "ALREADY_RETURNED", () -> ContractStatus.RETURNED.giveBack());
        rejected("종료 후 반납", "ALREADY_RETURNED", () -> ContractStatus.CLOSED.giveBack());
        rejected("인수 중 종료", "CONTRACT_STATE_INVALID", () -> ContractStatus.PICKED_UP.close());
        rejected("중복 종료", "CONTRACT_STATE_INVALID", () -> ContractStatus.CLOSED.close());
        rejected("인수 후 취소", "CONTRACT_STATE_INVALID", () -> ContractStatus.PICKED_UP.cancel());
        rejected("취소 후 인수", "CONTRACT_STATE_INVALID", () -> ContractStatus.CANCELLED.pickUp());
        ok("예약·인수만 차량을 점유한다",
                ContractStatus.RESERVED.occupying() && ContractStatus.PICKED_UP.occupying()
                        && !ContractStatus.RETURNED.occupying()
                        && !ContractStatus.CANCELLED.occupying());

        System.out.println();
        System.out.println("── 시각 규칙 검증 ────────────────────────────────────────");
        OffsetDateTime from = OffsetDateTime.of(2026, 3, 14, 10, 0, 0, 0, ZoneOffset.ofHours(9));
        OffsetDateTime to = from.plusDays(2);
        ContractTimeline base = new ContractTimeline(from, to, null, null);
        ok("약정 대여 2,880분", base.plannedMinutes() == 2880);
        ok("정시 인수", base.withPickedUpAt(from).pickedUpAt().equals(from));
        ok("30분 이른 인수 허용",
                base.withPickedUpAt(from.minusMinutes(30)).pickedUpAt() != null);
        rejected("2시간 이른 인수", "CONTRACT_STATE_INVALID",
                () -> base.withPickedUpAt(from.minusHours(2)));
        rejected("종료가 시작보다 빠른 예약", "RESERVATION_PERIOD_INVALID",
                () -> new ContractTimeline(to, from, null, null));
        rejected("시작과 종료가 같은 예약", "RESERVATION_PERIOD_INVALID",
                () -> new ContractTimeline(from, from, null, null));
        ContractTimeline picked = base.withPickedUpAt(from);
        ok("정상 반납", picked.withReturnedAt(to).usedMinutes() == 2880);
        rejected("인수보다 이른 반납", "RETURN_BEFORE_PICKUP",
                () -> picked.withReturnedAt(from.minusMinutes(1)));
        rejected("인수 없이 반납 시각만", "NOT_PICKED_UP_YET",
                () -> new ContractTimeline(from, to, null, to));
        ContractTimeline late = picked.withReturnedAt(to.plusMinutes(95));
        ok("연체 95분 계산", late.overdue() && late.overdueMinutes() == 95);
        ok("정시 반납은 연체 아님", !picked.withReturnedAt(to).overdue());

        System.out.printf("%n총 %d건 중 성공 %d건, 실패 %d건%n", pass + fail, pass, fail);
    }

    private static String tryStep(ContractStatus status, String action) {
        try {
            return switch (action) {
                case "pickUp" -> status.pickUp().name();
                case "giveBack" -> status.giveBack().name();
                case "close" -> status.close().name();
                default -> status.cancel().name();
            };
        } catch (ContractStateException ex) {
            return "거부";
        }
    }

    private static void ok(String note, boolean condition) {
        report(note, condition, condition ? "통과" : "조건 불일치");
    }

    private static void rejected(String note, String expectedCode, Runnable action) {
        try {
            action.run();
            report(note, false, "거부되지 않았다");
        } catch (ContractStateException ex) {
            boolean same = expectedCode.equals(ex.code());
            report(note, same, (same ? "거부 " : "코드 불일치 ") + ex.code() + " — " + ex.getMessage());
        }
    }

    private static void report(String note, boolean good, String detail) {
        if (good) {
            pass++;
        } else {
            fail++;
        }
        System.out.printf("  %-22s %-4s %s%n", note, good ? "PASS" : "FAIL", detail);
    }

    private ContractStateSelfCheck() {
    }
}
