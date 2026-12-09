package com.visionai.parking.domain.charging.occupancy;

/**
 * 충전기 종류. 허용 체류 시간이 종류마다 다르므로 판정의 입력이 된다.
 *
 * <p>급속과 완속의 허용 시간을 다르게 둔 까닭은 회전율이다. 급속 충전기는
 * 30분이면 충전이 끝나므로 한 대가 한 시간을 차지하면 뒤차 두 대가
 * 밀린다. 완속은 애초에 몇 시간 걸리는 설비이므로 같은 기준을 적용하면
 * 정상 이용자가 모두 위반자가 된다.</p>
 */
public enum ChargerKind {

    /** 급속 충전기(DC). 허용 체류 15분. */
    FAST("급속", 15),

    /** 완속 충전기(AC). 허용 체류 60분. */
    SLOW("완속", 60);

    private final String label;
    private final int defaultGraceMinutes;

    ChargerKind(String label, int defaultGraceMinutes) {
        this.label = label;
        this.defaultGraceMinutes = defaultGraceMinutes;
    }

    public String label() {
        return label;
    }

    /** 정책 테이블이 값을 주지 않을 때 쓰는 기본 허용 체류 시간(분). */
    public int defaultGraceMinutes() {
        return defaultGraceMinutes;
    }

    /**
     * 충전기 API 가 돌려주는 문자열을 enum 으로 바꾼다.
     *
     * <p>모르는 값이 들어오면 완속으로 떨어뜨린다. 급속으로 떨어뜨리면
     * 허용 시간이 짧아져 정상 이용자를 위반자로 만들 수 있다. 판정이
     * 애매할 때는 느슨한 쪽을 택하는 것이 민원을 줄인다.</p>
     */
    public static ChargerKind of(String raw) {
        if (raw == null) {
            return SLOW;
        }
        String value = raw.trim().toUpperCase();
        if (value.equals("FAST") || value.equals("DC") || value.equals("급속")) {
            return FAST;
        }
        return SLOW;
    }
}
