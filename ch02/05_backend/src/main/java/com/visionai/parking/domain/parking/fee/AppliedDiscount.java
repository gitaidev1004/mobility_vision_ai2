package com.visionai.parking.domain.parking.fee;

/**
 * 한 번의 정산에 적용되는 할인 한 건.
 *
 * @param code  할인 코드(영수증과 로그에 남는 식별자)
 * @param name  화면에 보여 줄 이름
 * @param kind  할인 방식
 * @param value 방식에 따른 값(퍼센트, 금액, 분)
 */
public record AppliedDiscount(String code, String name, DiscountKind kind,
                              int value) {

    public AppliedDiscount {
        if (value < 0) {
            throw new IllegalArgumentException("할인 값은 음수일 수 없다: " + value);
        }
        if (kind == DiscountKind.RATE && value > 100) {
            throw new IllegalArgumentException("정률 할인은 100%를 넘을 수 없다: " + value);
        }
    }

    /** 방문 차량 1시간 무료 같은 시간 할인을 만든다. */
    public static AppliedDiscount freeMinutes(String code, String name, int minutes) {
        return new AppliedDiscount(code, name, DiscountKind.FREE_MINUTES, minutes);
    }

    /** 10% 할인 같은 정률 할인을 만든다. */
    public static AppliedDiscount rate(String code, String name, int percent) {
        return new AppliedDiscount(code, name, DiscountKind.RATE, percent);
    }

    /** 2,000원 할인 같은 정액 할인을 만든다. */
    public static AppliedDiscount amount(String code, String name, int won) {
        return new AppliedDiscount(code, name, DiscountKind.AMOUNT, won);
    }
}
