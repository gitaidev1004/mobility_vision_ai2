package com.visionai.parking.domain.rental.inspection;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.rental.handover.HandoverType;

/**
 * 한 시점의 점검 결과 전체. 인수 때 하나, 반납 때 하나를 만든다.
 *
 * @param type        인수·반납 구분
 * @param odometerKm  계기판 주행거리(km)
 * @param fuelPercent 연료량(%)
 * @param results     항목별 결과
 */
public record InspectionSnapshot(HandoverType type, int odometerKm, int fuelPercent,
                                 List<ItemResult> results) {

    public InspectionSnapshot {
        if (type == null) {
            throw new RentalRuleException("INVALID_REQUEST", "인수·반납 구분이 없다");
        }
        if (odometerKm < 0) {
            throw new RentalRuleException("INVALID_REQUEST", "주행거리는 음수가 될 수 없다");
        }
        if (fuelPercent < 0 || fuelPercent > 100) {
            throw new RentalRuleException("INVALID_REQUEST",
                    "연료량은 0~100 사이여야 한다: " + fuelPercent);
        }
        results = results == null ? List.of() : List.copyOf(results);
    }

    /** 항목을 열쇠로 찾을 수 있게 바꾼다. 비교기가 두 스냅숏을 겹쳐 볼 때 쓴다. */
    public Map<InspectionItem, ItemResult> byItem() {
        Map<InspectionItem, ItemResult> map = new EnumMap<>(InspectionItem.class);
        for (ItemResult result : results) {
            map.put(result.item(), result);
        }
        return map;
    }

    /** 손상으로 기록된 항목 수 */
    public long damagedCount() {
        return results.stream().filter(result -> result.condition().damaged()).count();
    }

    /** 사진 의무를 어긴 항목이 있는가. */
    public List<ItemResult> photoViolations() {
        return results.stream().filter(result -> !result.photoSatisfied()).toList();
    }

    /** 외관 점검 항목이 모두 기록됐는가. 인수 점검을 끝내기 전에 확인한다. */
    public boolean exteriorComplete() {
        Map<InspectionItem, ItemResult> map = byItem();
        for (InspectionItem item : InspectionItem.values()) {
            if (item.exterior() && !map.containsKey(item)) {
                return false;
            }
        }
        return true;
    }
}
