package com.visionai.parking.domain.rental.notify;

/**
 * 알림 종류.
 *
 * <p>알림을 한 종류로 묶으면 담당자가 금세 무시하게 된다. 급한 것과 참고용을
 * 나누어야 급한 알림이 살아 있다.</p>
 */
public enum NotificationType {

    /** 번호 불일치로 인수가 막혔다. 즉시 처리해야 한다. */
    PLATE_MISMATCH("번호 불일치", true),
    /** 확인 요청이 들어왔다. 몇 분 안에 처리해야 한다. */
    VERIFICATION_REQUESTED("확인 요청", true),
    /** 반납 점검에서 신규 손상이 나왔다. */
    NEW_DAMAGE("신규 손상", true),
    /** 연료가 모자란 채로 반납됐다. 정산 때 확인한다. */
    FUEL_SHORTAGE("연료 부족", false),
    /** 반납 예정 시각이 지났다. */
    OVERDUE("연체", true),
    /** 점검 항목이 비어 있다. */
    INSPECTION_INCOMPLETE("점검 누락", false);

    private final String label;
    private final boolean urgent;

    NotificationType(String label, boolean urgent) {
        this.label = label;
        this.urgent = urgent;
    }

    public String label() {
        return label;
    }

    public boolean urgent() {
        return urgent;
    }
}
