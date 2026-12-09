package com.visionai.parking.domain.visit.policy;

/**
 * 방문 차량의 입·출차 시각이 예약 허용 시간과 어떻게 어긋났는지를 나타낸다.
 *
 * <p>'늦었다'와 '아예 다른 시간이다'를 한 칸에 몰아넣으면 안 된다. 10분 늦은
 * 손님은 그냥 들여보내면 되지만, 예약 시간이 세 시간 지난 차는 다른 일이
 * 벌어졌다고 보아야 한다. 현장에서 이 둘의 대응이 다르므로 값도 나누었다.</p>
 */
public enum WindowVerdict {

    /** 허용 시간 안에 들어왔다. */
    ON_TIME("정상", false),

    /** 허용 시간보다 이르지만 유예 안이다. */
    EARLY("조기 입차", false),

    /** 허용 시간이 지났지만 유예 안이다. */
    LATE("지연 입차", false),

    /** 유예를 벗어났다. 예약이 있어도 자동 통과시키지 않는다. */
    OUT_OF_WINDOW("허용 시간 벗어남", true),

    /** 들어오기는 제때 들어왔으나 체류가 길어졌다. */
    OVERSTAY("체류 시간 초과", true),

    /** 견줄 예약 자체가 없다. */
    NO_RESERVATION("예약 없음", true);

    private final String label;
    private final boolean alerting;

    WindowVerdict(String label, boolean alerting) {
        this.label = label;
        this.alerting = alerting;
    }

    /** 화면과 알림 문구에 쓰는 한글 이름. */
    public String label() {
        return label;
    }

    /** 관리사무소에 알림을 남겨야 하는 판정인가. */
    public boolean alerting() {
        return alerting;
    }
}
