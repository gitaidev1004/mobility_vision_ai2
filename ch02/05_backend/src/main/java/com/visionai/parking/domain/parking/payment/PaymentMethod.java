package com.visionai.parking.domain.parking.payment;

/** 결제 수단. */
public enum PaymentMethod {
    CARD,
    CASH,
    MOBILE,
    /** 정기권 면제 */
    PASS,
    /** 관리자가 손으로 정산 처리 */
    MANUAL
}
