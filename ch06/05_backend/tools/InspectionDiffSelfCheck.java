import java.util.ArrayList;
import java.util.List;

import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.InspectionComparator;
import com.visionai.parking.domain.rental.inspection.InspectionDiff;
import com.visionai.parking.domain.rental.inspection.InspectionItem;
import com.visionai.parking.domain.rental.inspection.InspectionSnapshot;
import com.visionai.parking.domain.rental.inspection.ItemChange;
import com.visionai.parking.domain.rental.inspection.ItemCondition;
import com.visionai.parking.domain.rental.inspection.ItemResult;

/**
 * 인수·반납 점검 비교기의 자기 검증 하네스.
 *
 * <p>비교기는 청구 금액의 근거가 되므로 경계값을 눈으로 확인해 두어야 한다.
 * 특히 "개선"은 보고 대상이 아니고 "악화"는 보고 대상이라는 구분이 중요하다.</p>
 */
public final class InspectionDiffSelfCheck {

    private static int pass;
    private static int fail;

    /** 외관 네 면과 유리·타이어·실내·비품을 모두 정상으로 채운 기본 점검표 */
    private static List<ItemResult> allOk() {
        List<ItemResult> results = new ArrayList<>();
        for (InspectionItem item : InspectionItem.values()) {
            if (item == InspectionItem.ODOMETER || item == InspectionItem.FUEL) {
                continue;
            }
            results.add(ItemResult.of(item, ItemCondition.OK));
        }
        return results;
    }

    /** 기본 점검표에서 한 항목만 바꾼 점검표 */
    private static List<ItemResult> with(InspectionItem target, ItemCondition condition) {
        List<ItemResult> results = new ArrayList<>();
        for (ItemResult result : allOk()) {
            results.add(result.item() == target
                    ? ItemResult.of(target, condition, "자기 검증용") : result);
        }
        return results;
    }

    private static InspectionSnapshot pickup(int km, int fuel, List<ItemResult> results) {
        return new InspectionSnapshot(HandoverType.PICKUP, km, fuel, results);
    }

    private static InspectionSnapshot ret(int km, int fuel, List<ItemResult> results) {
        return new InspectionSnapshot(HandoverType.RETURN, km, fuel, results);
    }

    public static void main(String[] args) {
        System.out.println("── 항목별 변화 판정 ──────────────────────────────────────");
        InspectionDiff same = InspectionComparator.compare(
                pickup(31_250, 90, allOk()), ret(31_980, 88, allOk()));
        ok("변화 없음은 보고 대상 0건", same.reportable().isEmpty());
        ok("주행거리 730km 계산", same.drivenKm() == 730);
        ok("연료 -2%는 오차로 본다", !same.fuelShortage());

        kind("정상 → 긁힘", InspectionItem.EXTERIOR_LEFT, ItemCondition.OK,
                ItemCondition.SCRATCH, ItemChange.ChangeKind.NEW_DAMAGE);
        kind("긁힘 → 찌그러짐", InspectionItem.EXTERIOR_LEFT, ItemCondition.SCRATCH,
                ItemCondition.DENT, ItemChange.ChangeKind.WORSENED);
        kind("찌그러짐 → 긁힘", InspectionItem.EXTERIOR_LEFT, ItemCondition.DENT,
                ItemCondition.SCRATCH, ItemChange.ChangeKind.REPAIRED);
        kind("긁힘 → 긁힘", InspectionItem.EXTERIOR_REAR, ItemCondition.SCRATCH,
                ItemCondition.SCRATCH, ItemChange.ChangeKind.SAME);
        kind("정상 → 오염", InspectionItem.INTERIOR, ItemCondition.OK,
                ItemCondition.DIRTY, ItemChange.ChangeKind.WORSENED);
        kind("정상 → 파손", InspectionItem.GLASS, ItemCondition.OK,
                ItemCondition.BROKEN, ItemChange.ChangeKind.NEW_DAMAGE);
        kind("비품 정상 → 분실", InspectionItem.ACCESSORY, ItemCondition.OK,
                ItemCondition.MISSING, ItemChange.ChangeKind.NEW_DAMAGE);

        System.out.println();
        System.out.println("── 기록 누락 판정 ────────────────────────────────────────");
        List<ItemResult> withoutTire = new ArrayList<>();
        for (ItemResult result : allOk()) {
            if (result.item() != InspectionItem.TIRE) {
                withoutTire.add(result);
            }
        }
        InspectionDiff missing = InspectionComparator.compare(
                pickup(10_000, 80, allOk()), ret(10_500, 80, withoutTire));
        ok("반납 점검 누락을 잡는다", hasKind(missing, ItemChange.ChangeKind.RETURN_MISSING));
        ok("누락은 보고 대상이다", missing.needsNotice());
        InspectionDiff extra = InspectionComparator.compare(
                pickup(10_000, 80, withoutTire), ret(10_500, 80, allOk()));
        ok("인수 기록 없음을 잡는다", hasKind(extra, ItemChange.ChangeKind.PICKUP_MISSING));

        System.out.println();
        System.out.println("── 주행거리·연료 규칙 ────────────────────────────────────");
        ok("같은 주행거리는 허용", InspectionComparator.compare(
                pickup(31_250, 90, allOk()), ret(31_250, 90, allOk())).drivenKm() == 0);
        rejected("반납 주행거리가 작다", "ODOMETER_DECREASED", () ->
                InspectionComparator.compare(pickup(31_250, 90, allOk()),
                        ret(31_200, 90, allOk())));
        rejected("계기판 입력 즉시 검사", "ODOMETER_DECREASED", () ->
                InspectionComparator.checkOdometer(31_250, 3_125));
        rejected("구분이 뒤바뀌었다", "INVALID_REQUEST", () ->
                InspectionComparator.compare(ret(10, 50, allOk()), pickup(20, 50, allOk())));
        rejected("연료량 범위 초과", "INVALID_REQUEST", () -> ret(10, 101, allOk()));
        rejected("주행거리 음수", "INVALID_REQUEST", () -> ret(-1, 50, allOk()));
        InspectionDiff fuel = InspectionComparator.compare(
                pickup(10_000, 95, allOk()), ret(10_900, 60, allOk()));
        ok("연료 -35%는 부족", fuel.fuelShortage() && fuel.fuelDelta() == -35);
        ok("연료 -5%는 오차", !InspectionComparator.compare(
                pickup(10_000, 95, allOk()), ret(10_100, 90, allOk())).fuelShortage());
        ok("연료 -6%는 부족", InspectionComparator.compare(
                pickup(10_000, 95, allOk()), ret(10_100, 89, allOk())).fuelShortage());
        ok("하루 평균 주행거리", InspectionComparator.dailyAverage(1_200, 2_880) == 600);

        System.out.println();
        System.out.println("── 사진 의무와 점검표 완결성 ─────────────────────────────");
        List<ItemResult> noPhoto = new ArrayList<>(allOk());
        noPhoto.removeIf(result -> result.item() == InspectionItem.EXTERIOR_FRONT);
        noPhoto.add(new ItemResult(InspectionItem.EXTERIOR_FRONT, ItemCondition.DENT, "사진 없음", 0));
        ok("손상인데 사진이 없으면 위반",
                ret(10, 50, noPhoto).photoViolations().size() == 1);
        List<ItemResult> withoutRight = new ArrayList<>(allOk());
        withoutRight.removeIf(result -> result.item() == InspectionItem.EXTERIOR_RIGHT);
        ok("외관 항목이 빠지면 미완결",
                !ret(10, 50, withoutRight).exteriorComplete());
        ok("타이어 누락은 외관 완결과 무관",
                ret(10, 50, withoutTire).exteriorComplete());
        ok("모두 채우면 완결", ret(10, 50, allOk()).exteriorComplete());

        System.out.println();
        System.out.println("── 신규 손상 두 건이 생긴 반납의 요약 ───────────────────");
        List<ItemResult> twoDamages = new ArrayList<>();
        for (ItemResult result : allOk()) {
            if (result.item() == InspectionItem.EXTERIOR_LEFT) {
                twoDamages.add(ItemResult.of(InspectionItem.EXTERIOR_LEFT,
                        ItemCondition.SCRATCH, "운전석 문 20cm"));
            } else if (result.item() == InspectionItem.TIRE) {
                twoDamages.add(ItemResult.of(InspectionItem.TIRE,
                        ItemCondition.BROKEN, "우측 뒤 측면 손상"));
            } else {
                twoDamages.add(result);
            }
        }
        InspectionDiff report = InspectionComparator.compare(
                pickup(31_250, 90, allOk()), ret(33_104, 45, twoDamages));
        System.out.println("  " + report.summary());
        for (ItemChange change : report.reportable()) {
            System.out.println("  · " + change.describe());
        }
        ok("신규 손상 2건", report.newDamages().size() == 2);
        ok("알림 대상", report.needsNotice());

        System.out.printf("%n총 %d건 중 성공 %d건, 실패 %d건%n", pass + fail, pass, fail);
    }

    private static boolean hasKind(InspectionDiff diff, ItemChange.ChangeKind kind) {
        return diff.changes().stream().anyMatch(change -> change.kind() == kind);
    }

    /** 한 항목만 바꾼 두 스냅숏을 비교해 변화 성격이 기대와 같은지 본다. */
    private static void kind(String note, InspectionItem item, ItemCondition from,
                             ItemCondition to, ItemChange.ChangeKind expected) {
        InspectionDiff diff = InspectionComparator.compare(
                pickup(20_000, 80, with(item, from)), ret(20_400, 78, with(item, to)));
        ItemChange found = diff.changes().stream()
                .filter(change -> change.item() == item).findFirst().orElse(null);
        boolean good = found != null && found.kind() == expected;
        report(note, good, found == null ? "항목을 찾지 못했다" : found.describe());
    }

    private static void ok(String note, boolean condition) {
        report(note, condition, condition ? "통과" : "조건 불일치");
    }

    private static void rejected(String note, String expectedCode, Runnable action) {
        try {
            action.run();
            report(note, false, "거부되지 않았다");
        } catch (RentalRuleException ex) {
            boolean same = expectedCode.equals(ex.code());
            report(note, same, (same ? "거부 " : "코드 불일치 ") + ex.code()
                    + " — " + ex.getMessage());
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

    private InspectionDiffSelfCheck() {
    }
}
