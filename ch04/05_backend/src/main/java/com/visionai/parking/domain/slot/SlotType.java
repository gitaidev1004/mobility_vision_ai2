package com.visionai.parking.domain.slot;

/**
 * 주차면 종류.
 *
 * <p>잔여 공간은 **종류별로** 안내해야 한다. 전체 12면이 남았어도 장애인
 * 전용이 0면이면 그 이용자에게는 만차다. "12면 남음"만 띄우고 보내면
 * 지하 3층까지 내려갔다가 되돌아 나오게 된다.</p>
 */
public enum SlotType {

    NORMAL("일반"),
    DISABLED("장애인 전용"),
    EV("전기차 전용");

    private final String label;

    SlotType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
