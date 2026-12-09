package com.visionai.parking.domain.rental.inspection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.rental.handover.HandoverType;

/**
 * 인수 점검과 반납 점검을 항목별로 겹쳐 차이를 뽑는 순수 비교기.
 *
 * <p>이 비교가 렌터카 업무의 돈이 걸린 자리다. "반납 때 흠집이 있다"는 사실만으로는
 * 청구할 수 없다. 인수 때 그 자리가 어땠는지와 짝지어야 비로소 신규 손상인지
 * 아닌지가 정해진다. 그래서 점검 데이터는 처음부터 비교를 전제로 설계해야 한다.</p>
 */
public final class InspectionComparator {

    private InspectionComparator() {
    }

    /**
     * 두 스냅숏을 비교한다.
     *
     * @throws RentalRuleException 구분이 뒤바뀌었거나 주행거리가 줄어든 경우
     */
    public static InspectionDiff compare(InspectionSnapshot pickup, InspectionSnapshot ret) {
        if (pickup == null || ret == null) {
            throw new RentalRuleException("INSPECTION_NOT_FOUND",
                    "인수·반납 점검 기록이 모두 있어야 비교할 수 있다");
        }
        if (pickup.type() != HandoverType.PICKUP || ret.type() != HandoverType.RETURN) {
            throw new RentalRuleException("INVALID_REQUEST",
                    "인수 기록과 반납 기록의 구분이 뒤바뀌었다");
        }
        if (ret.odometerKm() < pickup.odometerKm()) {
            throw new RentalRuleException("ODOMETER_DECREASED",
                    String.format("반납 주행거리 %,dkm 가 인수 주행거리 %,dkm 보다 작다",
                            ret.odometerKm(), pickup.odometerKm()));
        }

        Map<InspectionItem, ItemResult> before = pickup.byItem();
        Map<InspectionItem, ItemResult> after = ret.byItem();
        List<ItemChange> changes = new ArrayList<>();

        for (InspectionItem item : InspectionItem.values()) {
            ItemResult left = before.get(item);
            ItemResult right = after.get(item);
            if (left == null && right == null) {
                continue;
            }
            changes.add(changeOf(item, left, right));
        }

        return new InspectionDiff(ret.odometerKm() - pickup.odometerKm(),
                ret.fuelPercent() - pickup.fuelPercent(), changes);
    }

    /** 한 항목의 변화 성격을 정한다. */
    private static ItemChange changeOf(InspectionItem item, ItemResult left, ItemResult right) {
        if (left == null) {
            return new ItemChange(item, null, right.condition(),
                    ItemChange.ChangeKind.PICKUP_MISSING);
        }
        if (right == null) {
            return new ItemChange(item, left.condition(), null,
                    ItemChange.ChangeKind.RETURN_MISSING);
        }
        ItemCondition from = left.condition();
        ItemCondition to = right.condition();
        ItemChange.ChangeKind kind;
        if (from == to) {
            kind = ItemChange.ChangeKind.SAME;
        } else if (!from.damaged() && to.damaged()) {
            kind = ItemChange.ChangeKind.NEW_DAMAGE;
        } else if (to.worseThan(from)) {
            kind = ItemChange.ChangeKind.WORSENED;
        } else {
            kind = ItemChange.ChangeKind.REPAIRED;
        }
        return new ItemChange(item, from, to, kind);
    }

    /**
     * 반납 주행거리가 들어올 수 있는 값인지만 먼저 본다.
     *
     * <p>비교 전에 입력 화면에서 바로 막아야 하므로 따로 공개한다. 담당자가
     * 계기판 숫자를 한 자리 빼먹는 일은 생각보다 흔하다.</p>
     */
    public static void checkOdometer(int pickupKm, int returnKm) {
        if (returnKm < pickupKm) {
            throw new RentalRuleException("ODOMETER_DECREASED",
                    String.format("반납 주행거리 %,dkm 가 인수 주행거리 %,dkm 보다 작다",
                            returnKm, pickupKm));
        }
    }

    /** 하루 평균 주행거리. 장기 대여의 과다 주행 판단에 쓴다. */
    public static int dailyAverage(int drivenKm, long usedMinutes) {
        if (usedMinutes <= 0) {
            return drivenKm;
        }
        double days = Math.max(1.0, usedMinutes / 1440.0);
        return (int) Math.round(drivenKm / days);
    }
}
