package com.visionai.parking.domain.parking.session;

/**
 * 정산 상태.
 *
 * <p>EXEMPTED 를 PAID 와 구분해 둔 이유가 있다. 정기권 차량은 금액이 0원이라
 * PAID 로 적어도 숫자는 맞는다. 그러나 매출 집계에서 "0원 결제 건"이 쌓이면
 * 결제 건수와 매출이 따로 놀고, 정기권 이용 현황도 따로 셀 수 없다.</p>
 */
public enum PaymentStatus {
    /** 금액이 발생했으나 아직 받지 못함 */
    UNPAID,
    /** 정상 수납 */
    PAID,
    /** 정기권 등으로 면제 */
    EXEMPTED,
    /** 결제 시도가 실패함 */
    FAILED
}
