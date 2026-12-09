package com.visionai.parking.domain.visit;

/**
 * 관리사무소에 남기는 알림의 종류.
 *
 * <p>알림을 한 종류로 두면 목록이 금세 수백 건이 되고 아무도 보지 않게 된다.
 * 종류를 나누면 '미등록 차량만' 또는 '시간 초과만' 걸러 볼 수 있고, 종류별로
 * 처리 시간 통계를 내어 어느 알림이 쓸모없는지도 알 수 있다.</p>
 */
public enum AlertType {

    /** 등록도 예약도 아닌 차가 들어왔다. */
    UNREGISTERED("미등록 차량", 1),
    /** 예약은 있으나 허용 시간을 벗어났다. */
    OUT_OF_WINDOW("방문 시간 초과", 2),
    /** 들어온 지 오래됐는데 나가지 않았다. */
    OVERSTAY("체류 시간 초과", 3),
    /** 번호를 믿을 수 없어 사람이 확인해야 한다. */
    LOW_CONFIDENCE("인식 신뢰도 낮음", 2),
    /** 한 글자 차이 후보가 있어 확인이 필요하다. */
    SIMILAR_PLATE("유사 번호 확인", 2);

    private final String label;
    private final int severity;

    AlertType(String label, int severity) {
        this.label = label;
        this.severity = severity;
    }

    public String label() {
        return label;
    }

    /** 1 이 가장 급하다. 목록 기본 정렬에 쓴다. */
    public int severity() {
        return severity;
    }
}
