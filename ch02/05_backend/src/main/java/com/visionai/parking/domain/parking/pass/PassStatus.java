package com.visionai.parking.domain.parking.pass;

/** 정기권 상태. */
public enum PassStatus {
    /** 유효 */
    ACTIVE,
    /** 기간이 지남 */
    EXPIRED,
    /** 중도 해지 */
    CANCELLED
}
