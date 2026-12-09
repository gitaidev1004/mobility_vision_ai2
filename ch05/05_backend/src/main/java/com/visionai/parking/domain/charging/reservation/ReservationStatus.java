package com.visionai.parking.domain.charging.reservation;

/**
 * 충전 예약의 상태.
 *
 * <p>{@code RESERVED} 와 {@code CONFIRMED} 만 충전기 시간을 묶는다. DB 의
 * 배타 제약도 이 두 상태에만 걸려 있다. 취소된 예약이 시간을 계속
 * 묶으면 그 시간대를 아무도 못 쓰게 된다.</p>
 */
public enum ReservationStatus {

    RESERVED("예약됨", true),
    CONFIRMED("확정", true),
    ARRIVED("도착", false),
    CANCELLED("취소", false),
    NO_SHOW("미도착", false),
    CLOSED("종료", false);

    private final String label;
    private final boolean blocking;

    ReservationStatus(String label, boolean blocking) {
        this.label = label;
        this.blocking = blocking;
    }

    public String label() {
        return label;
    }

    /** 이 상태가 충전기 시간을 묶는지. DB 배타 제약의 WHERE 절과 짝이 맞는다. */
    public boolean blocking() {
        return blocking;
    }

    public boolean closed() {
        return this == CANCELLED || this == NO_SHOW || this == CLOSED;
    }
}
