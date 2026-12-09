package com.visionai.parking.domain.visit.policy;

/**
 * 방문 허용 시간 규칙의 값 묶음.
 *
 * <p>유예 시간과 체류 상한을 상수로 박아 두면 단지마다 다른 운영 규정을
 * 담을 수 없다. record 로 묶어 두면 관리사무소 설정 화면에서 읽은 값을
 * 그대로 끼워 넣을 수 있고, 시험할 때도 값만 바꿔 여러 조합을 돌릴 수
 * 있다.</p>
 *
 * @param graceMinutes    허용 시간 앞뒤로 눈감아 주는 분
 * @param maxStayMinutes  입차부터 출차까지 허용하는 최대 체류 분
 * @param maxWindowHours  예약 한 건이 가질 수 있는 최대 구간 길이(시간)
 * @param minLeadMinutes  지금으로부터 최소 몇 분 뒤부터 예약할 수 있는가
 */
public record VisitWindowRules(int graceMinutes, int maxStayMinutes,
                               int maxWindowHours, int minLeadMinutes) {

    /** 교재가 쓰는 기본값. 유예 30분, 체류 상한 6시간, 구간 12시간. */
    public static final VisitWindowRules DEFAULT =
            new VisitWindowRules(30, 360, 12, 0);

    public VisitWindowRules {
        if (graceMinutes < 0 || maxStayMinutes <= 0
                || maxWindowHours <= 0 || minLeadMinutes < 0) {
            throw new IllegalArgumentException(
                    "방문 허용 시간 규칙 값이 올바르지 않다: grace=" + graceMinutes
                            + ", maxStay=" + maxStayMinutes
                            + ", maxWindow=" + maxWindowHours
                            + ", minLead=" + minLeadMinutes);
        }
    }

    /** 유예만 바꾼 새 규칙을 만든다. */
    public VisitWindowRules withGrace(int minutes) {
        return new VisitWindowRules(minutes, maxStayMinutes,
                maxWindowHours, minLeadMinutes);
    }
}
