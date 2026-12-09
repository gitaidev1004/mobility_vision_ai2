package com.visionai.parking.domain.charging.occupancy;

/**
 * 장기 점유 판정 결과.
 *
 * <p>다섯 가지로 나눈 이유는 각 값이 서로 다른 후속 처리를 부르기
 * 때문이다. 화면에 보일 색이 다른 것이 아니라, 담당자가 할 일이 다르다.</p>
 *
 * <ul>
 *   <li>{@code NONE} — 할 일 없음</li>
 *   <li>{@code GRACE} — 지켜보기. 알림을 보내지 않는다.</li>
 *   <li>{@code CANDIDATE} — 알림 생성. 아직 과태료는 확정하지 않는다.</li>
 *   <li>{@code CONFIRMED} — 과태료 확정. 관리자가 눈으로 확인한 뒤에만 온다.</li>
 *   <li>{@code UNKNOWN} — 판정 보류. 관리자 확인 목록으로 보낸다.</li>
 * </ul>
 *
 * <p>{@code UNKNOWN} 을 따로 둔 것이 이 설계의 핵심이다. 처음에는 네 가지로
 * 만들고 데이터가 없으면 {@code NONE} 으로 떨어뜨렸다. 그러자 통신이 끊긴
 * 충전기의 장기 점유를 전부 놓쳤다. 반대로 {@code CANDIDATE} 로 떨어뜨리니
 * 통신 장애 한 번에 후보가 열 건씩 생겼다. 둘 다 틀렸고, 모른다는 사실
 * 자체를 값으로 남겨야 했다.</p>
 */
public enum OverstayVerdict {

    /** 충전 중이거나 차량이 이미 떠났다. */
    NONE("해당 없음", false),

    /** 충전은 끝났지만 허용 체류 시간 안이다. */
    GRACE("유예 중", false),

    /** 허용 체류 시간을 넘겼다. 알림 대상이다. */
    CANDIDATE("장기 점유 후보", true),

    /** 관리자가 확인해 과태료가 확정됐다. */
    CONFIRMED("장기 점유 확정", true),

    /** 충전 상태를 알 수 없다. 관리자 확인이 필요하다. */
    UNKNOWN("확인 필요", false);

    private final String label;
    private final boolean notifiable;

    OverstayVerdict(String label, boolean notifiable) {
        this.label = label;
        this.notifiable = notifiable;
    }

    public String label() {
        return label;
    }

    /** 알림을 생성해야 하는 판정인지. UNKNOWN 은 알림이 아니라 확인 목록이다. */
    public boolean notifiable() {
        return notifiable;
    }

    /** 과태료를 매길 수 있는 판정인지. 확정 전에는 금액을 청구하지 않는다. */
    public boolean billable() {
        return this == CONFIRMED;
    }
}
