package com.visionai.parking.domain.rental.inspection;

/**
 * 인수 때와 반납 때의 한 항목 비교 결과.
 *
 * @param item   점검 항목
 * @param before 인수 때 상태(기록이 없으면 null)
 * @param after  반납 때 상태(기록이 없으면 null)
 * @param kind   변화의 성격
 */
public record ItemChange(InspectionItem item, ItemCondition before,
                         ItemCondition after, ChangeKind kind) {

    /** 변화의 성격. 확인서와 청구 여부가 여기서 갈린다. */
    public enum ChangeKind {
        /** 인수 때와 같다 */
        SAME("변화 없음", false),
        /** 인수 때 정상이었는데 반납 때 손상 — 고객 책임 구간에서 생긴 손상 */
        NEW_DAMAGE("신규 손상", true),
        /** 이미 있던 손상이 더 심해졌다 */
        WORSENED("악화", true),
        /** 손상이 줄었다. 인수 점검 과장 기록을 걸러 내는 신호다. */
        REPAIRED("개선", false),
        /** 인수 때 기록이 없던 항목이 반납 때 생겼다 */
        PICKUP_MISSING("인수 기록 없음", true),
        /** 인수 때 있던 항목이 반납 때 빠졌다 */
        RETURN_MISSING("반납 점검 누락", true);

        private final String label;
        private final boolean report;

        ChangeKind(String label, boolean report) {
            this.label = label;
            this.report = report;
        }

        public String label() {
            return label;
        }

        /** 확인서에 올려야 하는 변화인가. */
        public boolean report() {
            return report;
        }
    }

    /** 확인서 한 줄로 쓸 설명 */
    public String describe() {
        String from = before == null ? "기록 없음" : before.label();
        String to = after == null ? "기록 없음" : after.label();
        return String.format("%s: %s → %s (%s)", item.label(), from, to, kind.label());
    }

    public boolean report() {
        return kind.report();
    }
}
