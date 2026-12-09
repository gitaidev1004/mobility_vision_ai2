package com.visionai.parking.domain.visit.policy;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * 방문 예약의 허용 시간을 판정하는 순수 계산기.
 *
 * <p>스프링도, JPA 도, 데이터베이스도 쓰지 않는다. 입력은 시각 세 개와
 * 규칙 하나뿐이고 출력은 {@link WindowDecision} 하나다. 이렇게 떼어 두면
 * JDK 만으로 수백 가지 경계값을 몇 초 만에 돌릴 수 있다. 예약 시간 규칙은
 * 운영 중에 가장 자주 바뀌는 부분이라, 바꿀 때마다 스프링 컨텍스트를
 * 올려야 한다면 아무도 손대지 않게 된다.</p>
 *
 * <p>시각은 모두 {@link OffsetDateTime} 으로 받는다. 방문객은 해외에서
 * 예약을 걸기도 하고, 관리사무소 PC 의 시간대가 잘못 잡혀 있는 일도
 * 흔하다. 오프셋을 달고 다니면 어느 쪽에서 만든 값이든 같은 순간을
 * 가리킨다.</p>
 */
public final class VisitWindowPolicy {

    private final VisitWindowRules rules;

    public VisitWindowPolicy(VisitWindowRules rules) {
        if (rules == null) {
            throw new IllegalArgumentException("규칙이 없다");
        }
        this.rules = rules;
    }

    public VisitWindowPolicy() {
        this(VisitWindowRules.DEFAULT);
    }

    public VisitWindowRules rules() {
        return rules;
    }

    /**
     * 예약 구간 자체가 성립하는지 본다. 예약을 만들 때 쓴다.
     *
     * @param from    방문 시작 예정 시각
     * @param to      방문 종료 예정 시각
     * @param now     지금 시각
     * @return 문제가 없으면 null, 있으면 거절 사유
     */
    public String validateWindow(OffsetDateTime from, OffsetDateTime to,
                                 OffsetDateTime now) {
        if (from == null || to == null) {
            return "방문 시작과 종료 시각이 모두 있어야 한다";
        }
        if (!to.isAfter(from)) {
            return "방문 종료 시각이 시작 시각보다 뒤여야 한다";
        }
        long hours = Duration.between(from, to).toHours();
        if (hours > rules.maxWindowHours()) {
            return "한 건의 방문 구간은 " + rules.maxWindowHours()
                    + "시간을 넘을 수 없다(요청 " + hours + "시간)";
        }
        if (rules.minLeadMinutes() > 0
                && from.isBefore(now.plusMinutes(rules.minLeadMinutes()))) {
            return "방문 시작 " + rules.minLeadMinutes() + "분 전까지 예약해야 한다";
        }
        if (to.isBefore(now)) {
            return "이미 지난 시각으로는 예약할 수 없다";
        }
        return null;
    }

    /**
     * 실제 입차 시각이 허용 구간 안인지 판정한다.
     *
     * <p>경계는 모두 '포함'으로 잡았다. 유예 30분이라면 29분 59초가 아니라
     * 30분 00초까지 통과한다. 사람은 '30분까지 봐준다'로 이해하므로, 코드가
     * 그렇게 동작하지 않으면 민원이 된다.</p>
     */
    public WindowDecision judgeEntry(OffsetDateTime from, OffsetDateTime to,
                                     OffsetDateTime enteredAt) {
        if (from == null || to == null) {
            return WindowDecision.of(WindowVerdict.NO_RESERVATION, 0,
                    "견줄 예약이 없다");
        }
        if (enteredAt == null) {
            return WindowDecision.of(WindowVerdict.NO_RESERVATION, 0,
                    "입차 시각이 없다");
        }

        OffsetDateTime earliest = from.minusMinutes(rules.graceMinutes());
        OffsetDateTime latest = to.plusMinutes(rules.graceMinutes());

        if (enteredAt.isBefore(earliest)) {
            long minutes = minutesBetween(enteredAt, from);
            return WindowDecision.of(WindowVerdict.OUT_OF_WINDOW, -minutes,
                    "예약 시작보다 " + minutes + "분 이르다(유예 "
                            + rules.graceMinutes() + "분 초과)");
        }
        if (enteredAt.isBefore(from)) {
            long minutes = minutesBetween(enteredAt, from);
            return WindowDecision.of(WindowVerdict.EARLY, -minutes,
                    "예약 시작보다 " + minutes + "분 이르지만 유예 안이다");
        }
        if (!enteredAt.isAfter(to)) {
            return WindowDecision.of(WindowVerdict.ON_TIME, 0,
                    "허용 시간 안에 입차했다");
        }
        if (!enteredAt.isAfter(latest)) {
            long minutes = minutesBetween(to, enteredAt);
            return WindowDecision.of(WindowVerdict.LATE, minutes,
                    "예약 종료보다 " + minutes + "분 늦었지만 유예 안이다");
        }
        long minutes = minutesBetween(to, enteredAt);
        return WindowDecision.of(WindowVerdict.OUT_OF_WINDOW, minutes,
                "예약 종료보다 " + minutes + "분 늦었다(유예 "
                        + rules.graceMinutes() + "분 초과)");
    }

    /**
     * 출차 시각으로 체류 시간 초과를 판정한다.
     *
     * <p>입차 판정과 따로 둔 이유는 시점이 다르기 때문이다. 입차는 차단기
     * 앞에서 즉시 판정해야 하고, 체류 초과는 차가 나갈 때나 야간 점검 배치가
     * 돌 때 뒤늦게 드러난다. 한 함수에 묶으면 입차 때마다 쓸모없는 계산을
     * 하게 되고, 아직 나가지 않은 차를 어떻게 다룰지도 애매해진다.</p>
     */
    public WindowDecision judgeExit(OffsetDateTime to, OffsetDateTime enteredAt,
                                    OffsetDateTime exitedAt) {
        if (to == null || enteredAt == null || exitedAt == null) {
            return WindowDecision.of(WindowVerdict.NO_RESERVATION, 0,
                    "입·출차 시각이 모두 있어야 체류를 잴 수 있다");
        }
        if (exitedAt.isBefore(enteredAt)) {
            return WindowDecision.of(WindowVerdict.OUT_OF_WINDOW, 0,
                    "출차 시각이 입차 시각보다 앞선다");
        }

        long stayed = minutesBetween(enteredAt, exitedAt);
        if (stayed > rules.maxStayMinutes()) {
            return WindowDecision.of(WindowVerdict.OVERSTAY,
                    stayed - rules.maxStayMinutes(),
                    "체류 " + stayed + "분으로 상한 " + rules.maxStayMinutes()
                            + "분을 넘었다");
        }

        OffsetDateTime latest = to.plusMinutes(rules.graceMinutes());
        if (exitedAt.isAfter(latest)) {
            long over = minutesBetween(latest, exitedAt);
            return WindowDecision.of(WindowVerdict.OVERSTAY, over,
                    "예약 종료 후 " + over + "분 더 머물렀다");
        }
        return WindowDecision.of(WindowVerdict.ON_TIME, 0,
                "체류 " + stayed + "분으로 허용 범위 안이다");
    }

    /**
     * 두 시각의 간격을 분으로 돌려준다. 초는 올린다.
     *
     * <p>1초를 버리면 유예 30분 0초에 들어온 차와 30분 59초에 들어온 차가
     * 같아진다. 올림을 쓰면 31분으로 계산되어 유예를 넘긴 것이 분명해진다.
     * 2장의 요금 계산기에서 쓴 것과 같은 규칙이다.</p>
     */
    public static long minutesBetween(OffsetDateTime start, OffsetDateTime end) {
        long seconds = Duration.between(start, end).getSeconds();
        return (seconds + 59) / 60;
    }
}
