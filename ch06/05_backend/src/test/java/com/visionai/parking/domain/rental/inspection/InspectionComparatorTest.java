package com.visionai.parking.domain.rental.inspection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.visionai.parking.domain.rental.RentalRuleException;
import com.visionai.parking.domain.rental.handover.HandoverType;

/** 점검 비교기 테스트. */
class InspectionComparatorTest {

    private InspectionSnapshot pickup(int km, int fuel, ItemCondition left) {
        return new InspectionSnapshot(HandoverType.PICKUP, km, fuel,
                List.of(ItemResult.of(InspectionItem.EXTERIOR_LEFT, left)));
    }

    private InspectionSnapshot ret(int km, int fuel, ItemCondition left) {
        return new InspectionSnapshot(HandoverType.RETURN, km, fuel,
                List.of(ItemResult.of(InspectionItem.EXTERIOR_LEFT, left)));
    }

    @Test
    @DisplayName("인수 때 없던 손상은 신규 손상이다")
    void newDamage() {
        InspectionDiff diff = InspectionComparator.compare(
                pickup(10_000, 90, ItemCondition.OK),
                ret(10_500, 85, ItemCondition.SCRATCH));
        assertThat(diff.hasNewDamage()).isTrue();
        assertThat(diff.drivenKm()).isEqualTo(500);
    }

    @Test
    @DisplayName("손상이 줄어든 것은 보고 대상이 아니다")
    void repairedIsNotReported() {
        InspectionDiff diff = InspectionComparator.compare(
                pickup(10_000, 90, ItemCondition.DENT),
                ret(10_100, 90, ItemCondition.SCRATCH));
        assertThat(diff.reportable()).isEmpty();
    }

    @Test
    @DisplayName("반납 주행거리가 더 작으면 막는다")
    void odometerCannotDecrease() {
        assertThatThrownBy(() -> InspectionComparator.compare(
                pickup(10_000, 90, ItemCondition.OK),
                ret(9_900, 90, ItemCondition.OK)))
                .isInstanceOf(RentalRuleException.class)
                .satisfies(error -> assertThat(((RentalRuleException) error).code())
                        .isEqualTo("ODOMETER_DECREASED"));
    }

    @Test
    @DisplayName("연료 5% 이내 차이는 계기판 오차로 본다")
    void smallFuelGapIsTolerated() {
        assertThat(InspectionComparator.compare(pickup(10_000, 90, ItemCondition.OK),
                ret(10_100, 85, ItemCondition.OK)).fuelShortage()).isFalse();
        assertThat(InspectionComparator.compare(pickup(10_000, 90, ItemCondition.OK),
                ret(10_100, 84, ItemCondition.OK)).fuelShortage()).isTrue();
    }
}
