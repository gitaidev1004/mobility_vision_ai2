package com.visionai.parking.domain.occupancy.policy;

/**
 * 주차면의 점유 상태.
 *
 * <p>선 침범(STRADDLING)을 네 번째 값으로 두지 않았다. 선에 걸친 차가 선
 * 면은 "모르는 면"이 아니라 "점유된 면인데 옆까지 넘어온 면"이다. 상태를
 * 셋으로 고정해 두면 잔여 공간 집계 질의가 {@code state = 'FREE'} 하나로
 * 끝나고, 부분 인덱스도 그대로 쓸 수 있다. 침범 여부는 별도 boolean 으로
 * 붙인다.</p>
 */
public enum SlotState {

    /** 비어 있음. 안내 화면의 잔여 대수에 포함된다. */
    FREE("공실"),
    /** 점유됨. */
    OCCUPIED("점유"),
    /** 판정 보류. 두 임계값 사이라 어느 쪽으로도 단정하지 않는다. */
    UNCERTAIN("확인 필요");

    private final String label;

    SlotState(String label) {
        this.label = label;
    }

    /** 화면에 그대로 쓰는 한글 표기. */
    public String label() {
        return label;
    }

    /** 잔여 공간으로 셀 수 있는 상태인가. 보류는 세지 않는다. */
    public boolean countsAsFree() {
        return this == FREE;
    }
}
