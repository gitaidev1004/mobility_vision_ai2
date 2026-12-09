package com.visionai.parking.domain.rental.inspection;

/**
 * 점검 항목 한 줄의 결과.
 *
 * @param item      점검 항목
 * @param condition 상태 등급
 * @param note      담당자 메모(없으면 빈 문자열)
 * @param photoCount 그 항목에 붙은 사진 수
 */
public record ItemResult(InspectionItem item, ItemCondition condition,
                         String note, int photoCount) {

    public ItemResult {
        if (item == null || condition == null) {
            throw new IllegalArgumentException("점검 항목과 상태는 필수다");
        }
        note = note == null ? "" : note.trim();
        if (photoCount < 0) {
            throw new IllegalArgumentException("사진 수는 음수가 될 수 없다");
        }
    }

    public static ItemResult of(InspectionItem item, ItemCondition condition) {
        return new ItemResult(item, condition, "", condition.damaged() ? 1 : 0);
    }

    public static ItemResult of(InspectionItem item, ItemCondition condition, String note) {
        return new ItemResult(item, condition, note, condition.damaged() ? 1 : 0);
    }

    /** 사진 의무를 지켰는가. 손상인데 사진이 없으면 확인서를 만들 수 없다. */
    public boolean photoSatisfied() {
        return !(item.photoRequired() && condition.damaged()) || photoCount > 0;
    }
}
