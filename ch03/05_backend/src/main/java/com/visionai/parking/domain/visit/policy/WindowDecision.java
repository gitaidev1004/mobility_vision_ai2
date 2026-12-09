package com.visionai.parking.domain.visit.policy;

/**
 * 허용 시간 판정 결과 한 건.
 *
 * @param verdict       판정 값
 * @param offsetMinutes 기준에서 벗어난 분. 이르면 음수, 늦으면 양수, 정상이면 0
 * @param reason        화면과 알림에 그대로 쓸 수 있는 설명
 */
public record WindowDecision(WindowVerdict verdict, long offsetMinutes,
                             String reason) {

    /** 통과시켜도 되는 판정인가. */
    public boolean passable() {
        return !verdict.alerting();
    }

    static WindowDecision of(WindowVerdict verdict, long offsetMinutes,
                             String reason) {
        return new WindowDecision(verdict, offsetMinutes, reason);
    }

    @Override
    public String toString() {
        return verdict.name() + "(" + offsetMinutes + "분) " + reason;
    }
}
