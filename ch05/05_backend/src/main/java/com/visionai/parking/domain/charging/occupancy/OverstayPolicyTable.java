package com.visionai.parking.domain.charging.occupancy;

/**
 * 장기 점유 정책값 테이블.
 *
 * <p>값을 코드 안에 숨기지 않고 record 하나로 모은 이유는, 운영 중에 가장
 * 자주 바뀌는 것이 바로 이 숫자들이기 때문이다. 충전소를 한 곳 더 열면
 * 그곳의 허용 체류가 20분일 수 있고, 민원이 늘면 과태료를 내려야 한다.
 * 판정 논리는 그대로 두고 이 테이블만 갈아 끼울 수 있어야 한다.</p>
 *
 * @param fastGraceMinutes   급속 충전기 허용 체류 시간(분)
 * @param slowGraceMinutes   완속 충전기 허용 체류 시간(분)
 * @param dataGapLimitSec    충전기 응답 누락을 UNKNOWN 으로 볼 임계(초)
 * @param departureGapSec    카메라가 차량을 못 본 시간이 이만큼 넘으면 출차로 본다(초)
 * @param fastBaseFee        급속 초과 시 기본 과태료(원)
 * @param slowBaseFee        완속 초과 시 기본 과태료(원)
 * @param fastPerMinuteFee   급속 초과 1분당 금액(원)
 * @param slowPerMinuteFee   완속 초과 1분당 금액(원)
 * @param feeCap             1건당 과태료 상한(원)
 * @param registeredRatePct  등록 전기차 감액 후 적용 비율(%)
 * @param truncateUnit       금액 절사 단위(원)
 */
public record OverstayPolicyTable(
        int fastGraceMinutes,
        int slowGraceMinutes,
        int dataGapLimitSec,
        int departureGapSec,
        int fastBaseFee,
        int slowBaseFee,
        int fastPerMinuteFee,
        int slowPerMinuteFee,
        int feeCap,
        int registeredRatePct,
        int truncateUnit
) {

    /** 교재가 쓰는 기본 정책. */
    public static OverstayPolicyTable defaults() {
        return new OverstayPolicyTable(
                15,       // 급속 15분
                60,       // 완속 60분
                600,      // 10분 이상 응답 없으면 모른다고 본다
                180,      // 3분 넘게 안 보이면 떠난 것으로 본다
                5_000,    // 급속 기본 과태료
                2_000,    // 완속 기본 과태료
                300,      // 급속 분당
                100,      // 완속 분당
                100_000,  // 상한 10만원
                85,       // 등록 차량은 85% 만 부과
                10        // 10원 절사
        );
    }

    public OverstayPolicyTable {
        if (fastGraceMinutes < 0 || slowGraceMinutes < 0) {
            throw new IllegalArgumentException("허용 체류 시간은 음수가 될 수 없다");
        }
        if (truncateUnit <= 0) {
            throw new IllegalArgumentException("절사 단위는 1 이상이어야 한다");
        }
        if (registeredRatePct < 0 || registeredRatePct > 100) {
            throw new IllegalArgumentException("감액 비율은 0~100 사이여야 한다");
        }
    }

    /** 충전기 종류별 허용 체류 시간(분). */
    public int graceMinutes(ChargerKind kind) {
        return kind == ChargerKind.FAST ? fastGraceMinutes : slowGraceMinutes;
    }

    /** 충전기 종류별 기본 과태료(원). */
    public int baseFee(ChargerKind kind) {
        return kind == ChargerKind.FAST ? fastBaseFee : slowBaseFee;
    }

    /** 충전기 종류별 분당 과태료(원). */
    public int perMinuteFee(ChargerKind kind) {
        return kind == ChargerKind.FAST ? fastPerMinuteFee : slowPerMinuteFee;
    }
}
