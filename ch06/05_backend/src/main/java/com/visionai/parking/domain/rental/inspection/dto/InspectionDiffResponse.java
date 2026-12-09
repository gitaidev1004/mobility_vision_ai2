package com.visionai.parking.domain.rental.inspection.dto;

import java.util.List;

import com.visionai.parking.domain.rental.inspection.InspectionDiff;
import com.visionai.parking.domain.rental.inspection.ItemChange;

/**
 * 인수·반납 점검 비교 결과.
 *
 * @param drivenKm      주행한 거리
 * @param fuelDelta     연료량 변화(%)
 * @param hasNewDamage  신규 손상이 있는가
 * @param fuelShortage  연료가 모자란가
 * @param summary       한 줄 요약
 * @param changes       보고 대상 변화 목록
 */
public record InspectionDiffResponse(int drivenKm, int fuelDelta, boolean hasNewDamage,
                                     boolean fuelShortage, String summary,
                                     List<ChangeView> changes) {

    /**
     * 변화 한 줄.
     *
     * @param item        항목 이름
     * @param itemLabel   한글 항목명
     * @param before      인수 때 상태
     * @param after       반납 때 상태
     * @param kind        변화 성격
     * @param kindLabel   한글 변화 성격
     * @param description 확인서에 쓸 문장
     */
    public record ChangeView(String item, String itemLabel, String before, String after,
                             String kind, String kindLabel, String description) {

        static ChangeView of(ItemChange change) {
            return new ChangeView(change.item().name(), change.item().label(),
                    change.before() == null ? null : change.before().name(),
                    change.after() == null ? null : change.after().name(),
                    change.kind().name(), change.kind().label(), change.describe());
        }
    }

    public static InspectionDiffResponse of(InspectionDiff diff) {
        return new InspectionDiffResponse(diff.drivenKm(), diff.fuelDelta(),
                diff.hasNewDamage(), diff.fuelShortage(), diff.summary(),
                diff.reportable().stream().map(ChangeView::of).toList());
    }
}
