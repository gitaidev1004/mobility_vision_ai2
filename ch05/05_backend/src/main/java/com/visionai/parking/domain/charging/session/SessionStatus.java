package com.visionai.parking.domain.charging.session;

import com.visionai.parking.domain.charging.station.ChargerState;

/**
 * 충전 세션의 업무 상태.
 *
 * <p>충전기 상태와 이름이 겹치지만 뜻이 다르다. 충전기의 FINISHING 은
 * "전류 끊고 커넥터 대기"이고, 세션의 FINISHING 은 "충전 완료, 체류
 * 시간 계산 시작"이다. 같은 이름을 쓰되 변환을 한곳에 모아 두어야
 * 두 뜻이 코드 전체로 번지지 않는다.</p>
 */
public enum SessionStatus {

    PREPARING("준비 중", true),
    CHARGING("충전 중", true),
    FINISHING("충전 완료", true),
    CLOSED("종료", false),
    ERROR("오류", false),
    UNKNOWN("상태 불명", true);

    private final String label;
    private final boolean active;

    SessionStatus(String label, boolean active) {
        this.label = label;
        this.active = active;
    }

    public String label() {
        return label;
    }

    /**
     * 살아 있는 세션인지.
     *
     * <p>DB 의 부분 유일 인덱스 uk_session_active 는 PREPARING, CHARGING,
     * FINISHING 셋에만 걸려 있다. UNKNOWN 을 그 집합에 넣지 않은 것은
     * 의도된 것이다. 상태를 모르는 세션까지 유일성을 강제하면, 통신이
     * 끊긴 충전기에 새 세션을 열 수 없어 복구가 막힌다.</p>
     */
    public boolean active() {
        return active;
    }

    /** 충전기 상태를 세션 상태로 옮긴다. */
    public static SessionStatus from(ChargerState state) {
        return switch (state) {
            case AVAILABLE -> CLOSED;
            case PREPARING -> PREPARING;
            case CHARGING -> CHARGING;
            case FINISHING -> FINISHING;
            case FAULTED -> ERROR;
        };
    }
}
