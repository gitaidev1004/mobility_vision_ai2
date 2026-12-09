package com.visionai.parking.domain.parking.fee;

import java.util.List;

/**
 * 요금 계산 결과의 내역.
 *
 * <p>최종 금액만 돌려주면 "왜 이 금액인가"를 설명할 수 없다. 정산 창구에서
 * 가장 많이 받는 질문이 그것이므로, 중간 값을 모두 담아 화면과 영수증이
 * 그대로 쓸 수 있게 한다.</p>
 *
 * @param parkedMinutes     실제 주차 시간(분, 초는 올림)
 * @param freeMinutes       적용된 무료 시간(정책 + 시간 할인)
 * @param chargeableMinutes 과금 대상 시간(분)
 * @param dayCount          24시간 단위로 끊은 날 수
 * @param grossAmount       할인 전 금액(원)
 * @param discountAmount    실제로 깎인 금액(원)
 * @param finalAmount       10원 단위로 절사한 청구 금액(원)
 * @param exempt            정기권 등으로 전액 면제되었는지 여부
 * @param discounts         적용된 할인 목록
 */
public record FeeBreakdown(
        long parkedMinutes,
        long freeMinutes,
        long chargeableMinutes,
        int dayCount,
        long grossAmount,
        long discountAmount,
        long finalAmount,
        boolean exempt,
        List<AppliedDiscount> discounts
) {

    public FeeBreakdown {
        discounts = discounts == null ? List.of() : List.copyOf(discounts);
    }

    /** 정기권 차량처럼 금액이 발생하지 않는 결과를 만든다. */
    public static FeeBreakdown exempt(long parkedMinutes) {
        return new FeeBreakdown(parkedMinutes, parkedMinutes, 0, 0,
                0, 0, 0, true, List.of());
    }

    /** 화면에 한 줄로 보여 줄 설명을 만든다. */
    public String summary() {
        if (exempt) {
            return "정기권 차량 — 면제";
        }
        long hours = parkedMinutes / 60;
        long minutes = parkedMinutes % 60;
        return String.format("%d시간 %d분 · 기본 %,d원 · 할인 %,d원 · 청구 %,d원",
                hours, minutes, grossAmount, discountAmount, finalAmount);
    }
}
