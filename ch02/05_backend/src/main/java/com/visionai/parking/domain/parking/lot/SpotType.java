package com.visionai.parking.domain.parking.lot;

/**
 * 주차면 종류. PostgreSQL 의 spot_type ENUM 과 짝을 이룬다.
 *
 * <p>2장에서는 통계와 화면 표시에만 쓴다. 어느 차가 어느 면에 섰는지 판정하는
 * 일은 번호판 인식만으로는 할 수 없고, 4장에서 주차면 점유 탐지를 따로
 * 다룬다. 번호판이 읽혔다고 해서 그 차가 특정 면에 섰다고 단정하면,
 * 통로에 잠깐 선 차량까지 주차로 집계된다.</p>
 */
public enum SpotType {
    /** 일반 */
    NORMAL,
    /** 장애인 전용 */
    DISABLED,
    /** 전기차 충전 구역(5장에서 본격적으로 다룬다) */
    EV,
    /** 경차 전용 */
    COMPACT,
    /** 여성 우선 */
    WOMEN
}
