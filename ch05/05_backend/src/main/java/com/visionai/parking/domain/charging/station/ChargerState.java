package com.visionai.parking.domain.charging.station;

import java.util.EnumSet;
import java.util.Set;

/**
 * 충전기가 보고하는 상태. 09_charger_sim 의 state.py 와 같은 집합이다.
 *
 * <p>전이표를 자바 쪽에도 둔 까닭은, 충전기가 늘 올바른 순서로 보고하지
 * 않기 때문이다. 모뎀이 재접속하면 CHARGING 을 건너뛰고 FINISHING 이
 * 먼저 오기도 한다. 그 보고를 그대로 받으면 충전 시작 시각이 비어 있는
 * 완료 세션이 생기고, 체류 시간 계산이 어긋난다. 받을 수 있는 전이만
 * 받고 나머지는 기록해 두었다가 사람이 본다.</p>
 */
public enum ChargerState {

    AVAILABLE("이용 가능"),
    PREPARING("준비 중"),
    CHARGING("충전 중"),
    FINISHING("충전 완료"),
    FAULTED("점검 필요");

    private final String label;

    ChargerState(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** 커넥터가 꽂혀 있는 상태. 차량이 구역을 차지하고 있다는 뜻이다. */
    public boolean plugged() {
        return this == PREPARING || this == CHARGING || this == FINISHING;
    }

    /** 전류가 흐르는 상태. 장기 점유 판정에서 '충전 중'의 근거다. */
    public boolean energized() {
        return this == CHARGING;
    }

    /** 이 상태에서 갈 수 있는 다음 상태들. */
    public Set<ChargerState> allowedNext() {
        return switch (this) {
            case AVAILABLE -> EnumSet.of(PREPARING, FAULTED);
            case PREPARING -> EnumSet.of(CHARGING, AVAILABLE, FAULTED);
            case CHARGING -> EnumSet.of(FINISHING, FAULTED);
            case FINISHING -> EnumSet.of(AVAILABLE, FAULTED);
            case FAULTED -> EnumSet.of(AVAILABLE);
        };
    }

    public boolean canMoveTo(ChargerState target) {
        return target != null && (target == this || allowedNext().contains(target));
    }

    /** 알 수 없는 문자열은 FAULTED 로 떨어뜨린다. 모르는 상태는 점검 대상이다. */
    public static ChargerState of(String raw) {
        if (raw == null) {
            return FAULTED;
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return FAULTED;
        }
    }
}
