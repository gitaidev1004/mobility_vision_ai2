package com.visionai.parking.domain.rental.inspection;

import java.util.List;

/**
 * 인수 점검과 반납 점검의 차이 전체.
 *
 * @param drivenKm   반납 주행거리 − 인수 주행거리
 * @param fuelDelta  반납 연료량 − 인수 연료량(%)
 * @param changes    항목별 변화 전체
 */
public record InspectionDiff(int drivenKm, int fuelDelta, List<ItemChange> changes) {

    public InspectionDiff {
        changes = changes == null ? List.of() : List.copyOf(changes);
    }

    /** 확인서에 올려야 하는 변화만 추린다. */
    public List<ItemChange> reportable() {
        return changes.stream().filter(ItemChange::report).toList();
    }

    /** 신규 손상 목록 */
    public List<ItemChange> newDamages() {
        return changes.stream()
                .filter(change -> change.kind() == ItemChange.ChangeKind.NEW_DAMAGE)
                .toList();
    }

    public boolean hasNewDamage() {
        return !newDamages().isEmpty();
    }

    /** 연료를 채워 오지 않았는가. 5% 이내 차이는 계기판 오차로 보고 넘긴다. */
    public boolean fuelShortage() {
        return fuelDelta < -5;
    }

    /** 담당자에게 알림을 보내야 하는가. */
    public boolean needsNotice() {
        return hasNewDamage() || fuelShortage()
                || changes.stream().anyMatch(
                        change -> change.kind() == ItemChange.ChangeKind.RETURN_MISSING);
    }

    /** 요약 한 줄. 알림 메시지의 제목으로 쓴다. */
    public String summary() {
        return String.format("주행 %,dkm · 연료 %+d%% · 신규 손상 %d건 · 보고 대상 %d건",
                drivenKm, fuelDelta, newDamages().size(), reportable().size());
    }
}
