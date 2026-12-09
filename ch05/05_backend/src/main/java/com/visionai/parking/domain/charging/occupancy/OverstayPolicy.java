package com.visionai.parking.domain.charging.occupancy;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * 장기 점유 판정기 — 프레임워크에 의존하지 않는 순수 자바.
 *
 * <p>스프링 빈으로 만들지 않은 이유는 시험 속도다. 이 판정에는 경계값이
 * 스물 몇 개 있고, 정책 숫자를 하나 바꾸면 전부 다시 돌려야 한다. 스프링
 * 컨텍스트를 올리면 한 번에 몇 초가 걸리지만, JDK 만으로 돌리면 전체가
 * 0.1초 안에 끝난다. 그래서 판정 논리는 이 클래스에 모으고, 스프링 쪽은
 * 이 클래스를 불러 쓰는 얇은 서비스만 둔다.</p>
 *
 * <h2>판정 순서</h2>
 * <p>검사 순서 자체가 정책이다. 아래 순서를 바꾸면 결과가 달라진다.</p>
 * <ol>
 *   <li>충전기 응답이 임계 이상 끊겼는가 → UNKNOWN</li>
 *   <li>카메라 관측이 아예 없는가 → UNKNOWN</li>
 *   <li>충전 종료 시각이 없는가 → NONE(충전 중)</li>
 *   <li>관측 시각이 종료 시각보다 이른가 → UNKNOWN(시각 역전)</li>
 *   <li>차량을 한동안 못 봤는가 → NONE(출차)</li>
 *   <li>체류가 허용 시간 안인가 → GRACE</li>
 *   <li>넘겼는가 → CANDIDATE, 관리자 확인이 있으면 CONFIRMED</li>
 * </ol>
 *
 * <p>1번을 가장 앞에 둔 것이 핵심이다. 데이터가 믿을 만한지 먼저 묻지 않고
 * 판정에 들어가면, 통신 장애가 그대로 위반 통보가 되어 나간다.</p>
 */
public final class OverstayPolicy {

    private final OverstayPolicyTable table;

    public OverstayPolicy(OverstayPolicyTable table) {
        if (table == null) {
            throw new IllegalArgumentException("정책 테이블은 필수다");
        }
        this.table = table;
    }

    public static OverstayPolicy withDefaults() {
        return new OverstayPolicy(OverstayPolicyTable.defaults());
    }

    public OverstayPolicyTable table() {
        return table;
    }

    // ------------------------------------------------------------ 판정
    /** 입력 한 건을 판정한다. */
    public OverstayDecision judge(OverstayRequest request) {
        ChargerKind kind = request.chargerKind();
        int grace = table.graceMinutes(kind);

        // 1. 데이터가 믿을 만한지 먼저 본다.
        if (request.dataGapSeconds() > table.dataGapLimitSec()) {
            return OverstayDecision.unknown(grace,
                    "충전기 응답 누락 " + request.dataGapSeconds() + "초(임계 "
                            + table.dataGapLimitSec() + "초)");
        }

        // 2. 카메라가 한 번도 못 봤으면 차가 있는지조차 모른다.
        if (request.lastSeenAt() == null) {
            return OverstayDecision.unknown(grace, "차량 관측 기록 없음");
        }

        // 3. 종료 시각이 없으면 아직 충전 중이다.
        if (request.chargeEndedAt() == null) {
            return OverstayDecision.none(grace, "충전 진행 중");
        }

        // 4. 차를 마지막으로 본 시각이 충전 종료보다 이르면 두 데이터가 어긋난다.
        //    충전기 시계와 카메라 서버 시계가 벌어진 현장에서 실제로 나온다.
        long skewSec = Duration.between(request.lastSeenAt(),
                request.chargeEndedAt()).getSeconds();
        if (skewSec > 0) {
            return OverstayDecision.unknown(grace,
                    "관측 시각이 충전 종료보다 " + skewSec + "초 이르다");
        }

        // 5. 한동안 차가 안 보이면 떠난 것으로 본다.
        long unseenSec = Duration.between(request.lastSeenAt(),
                request.now()).getSeconds();
        if (unseenSec > table.departureGapSec()) {
            return OverstayDecision.none(grace,
                    "출차 추정(" + unseenSec + "초간 미관측)");
        }

        // 6. 충전 완료 후 머문 시간을 분으로 내림한다.
        long dwellMinutes = floorMinutes(request.chargeEndedAt(),
                request.lastSeenAt());
        if (dwellMinutes <= grace) {
            return new OverstayDecision(OverstayVerdict.GRACE, dwellMinutes,
                    grace, 0L, 0,
                    "허용 체류 " + grace + "분 이내");
        }

        // 7. 넘겼다. 관리자 확인이 있으면 확정으로 올린다.
        long overMinutes = dwellMinutes - grace;
        int fee = fee(kind, overMinutes, request.registered());
        OverstayVerdict verdict = request.adminConfirmed()
                ? OverstayVerdict.CONFIRMED : OverstayVerdict.CANDIDATE;
        String reason = request.adminConfirmed()
                ? "관리자 확인 완료, 초과 " + overMinutes + "분"
                : "허용 체류 " + grace + "분 초과 " + overMinutes + "분";
        return new OverstayDecision(verdict, dwellMinutes, grace, overMinutes,
                fee, reason);
    }

    // ------------------------------------------------------------ 금액
    /**
     * 과태료를 계산한다. 금액은 끝까지 정수(원)로만 다룬다.
     *
     * <p>절사를 마지막에 한 번만 하는 것이 중요하다. 감액을 적용한 뒤
     * 절사해야 하고, 그 반대로 하면 1원 단위가 남는다. 예를 들어 급속
     * 20분 초과의 등록 차량은 5,000 + 300×20 = 11,000 원에 85% 를 적용해
     * 9,350 원이 되고, 10원 절사로 그대로 9,350 원이다. 분당 금액이
     * 홀수인 정책으로 바꾸면 여기서 끝자리가 떨어진다.</p>
     *
     * @param kind        충전기 종류
     * @param overMinutes 허용 시간 초과 분
     * @param registered  등록 전기차 여부
     * @return 절사까지 끝낸 과태료(원)
     */
    public int fee(ChargerKind kind, long overMinutes, boolean registered) {
        if (overMinutes <= 0) {
            return 0;
        }
        long raw = (long) table.baseFee(kind)
                + (long) table.perMinuteFee(kind) * overMinutes;
        raw = Math.min(raw, table.feeCap());
        if (registered) {
            // 정수 나눗셈이 버림이므로 감액은 항상 이용자에게 유리하게 떨어진다.
            raw = raw * table.registeredRatePct() / 100L;
        }
        long unit = table.truncateUnit();
        return (int) (raw / unit * unit);
    }

    // ------------------------------------------------------------ 보조
    /**
     * 두 시각의 차이를 분으로 내림한다.
     *
     * <p>올림이 아니라 내림을 쓴다. 요금 계산(2장)에서는 초를 올렸지만,
     * 제재는 반대다. 15분 59초를 16분으로 올려 과태료를 매기면 이용자가
     * 수긍하지 않는다. 같은 프로젝트 안에서 올림과 내림이 섞이는 것이
     * 어색해 보이지만, 돈을 받는 계산과 벌을 주는 계산의 기준이 다른
     * 것은 의도된 것이다.</p>
     */
    static long floorMinutes(OffsetDateTime from, OffsetDateTime to) {
        long seconds = Duration.between(from, to).getSeconds();
        return seconds <= 0 ? 0L : seconds / 60L;
    }
}
