package com.visionai.parking.domain.visit;

/**
 * 방문 예약의 상태.
 *
 * <p>상태를 일곱 개로 나눈 이유는 화면이 아니라 질의 때문이다. '예약됨'
 * 하나로 두면 '아직 승인 안 난 건'과 '승인받고 기다리는 건'을 가를 수 없어
 * 관리사무소 대기 목록을 만들 수 없다. 반대로 더 잘게 나누면 상태 전이
 * 그림이 사람이 읽을 수 없게 된다.</p>
 */
public enum VisitStatus {

    /** 입주민이 신청했고 관리사무소 승인을 기다린다. */
    REQUESTED("승인 대기", true, true),
    /** 관리사무소가 승인했다. 입차 대조 대상이다. */
    APPROVED("승인", true, true),
    /** 관리사무소가 반려했다. */
    REJECTED("반려", false, false),
    /** 입주민이 취소했다. */
    CANCELLED("취소", false, false),
    /** 차가 실제로 들어왔다. */
    ENTERED("입차", false, false),
    /** 차가 나갔다. */
    COMPLETED("완료", false, false),
    /** 허용 시간이 지나도록 들어오지 않았다. */
    EXPIRED("기간 만료", false, false);

    private final String label;
    private final boolean active;
    private final boolean enterable;

    VisitStatus(String label, boolean active, boolean enterable) {
        this.label = label;
        this.active = active;
        this.enterable = enterable;
    }

    /** 화면에 보여 줄 한글 이름. */
    public String label() {
        return label;
    }

    /**
     * 기간 겹침 검사와 입차 대조의 대상인가.
     *
     * <p>이 값이 DB 의 배타 제약 조건과 짝을 이룬다. SQL 쪽 WHERE 절에
     * 'REQUESTED','APPROVED' 두 개를 적어 두었으므로, 여기에 상태를 하나
     * 더 추가하면 SQL 도 같이 고쳐야 한다. 두 곳이 어긋나면 애플리케이션은
     * 통과시키는데 DB 가 거부하는 기묘한 오류가 난다.</p>
     */
    public boolean active() {
        return active;
    }

    /** 이 상태에서 입차 처리를 할 수 있는가. */
    public boolean enterable() {
        return enterable;
    }
}
