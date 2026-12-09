package com.visionai.parking.domain.parking.fee;

/**
 * 할인 방식 구분.
 *
 * <p>세 가지를 따로 둔 이유는 적용 순서가 서로 다르기 때문이다. 무료 시간
 * 할인은 금액을 계산하기 <em>전에</em> 주차 시간에서 빼야 하고, 정률 할인은
 * 총액이 나온 <em>뒤에</em> 비율로 깎아야 한다. 한 종류로 뭉뚱그리면 "30분
 * 무료 쿠폰"과 "10% 할인"을 같은 자리에서 처리하게 되어 금액이 틀어진다.</p>
 */
public enum DiscountKind {

    /** 정률 할인. value 는 백분율(10 이면 10%)이다. */
    RATE,
    /** 정액 할인. value 는 금액(원)이다. */
    AMOUNT,
    /** 무료 시간 추가. value 는 분이며, 과금 시간에서 먼저 뺀다. */
    FREE_MINUTES
}
