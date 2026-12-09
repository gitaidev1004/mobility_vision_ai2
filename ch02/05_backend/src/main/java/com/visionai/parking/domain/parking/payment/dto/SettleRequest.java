package com.visionai.parking.domain.parking.payment.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import com.visionai.parking.domain.parking.payment.PaymentMethod;

/**
 * 수동 정산 요청.
 *
 * @param amount 받은 금액. 서버가 청구 금액과 맞춰 보므로 화면 값을 그대로
 *               믿지 않는다.
 */
public record SettleRequest(
        @NotNull Long sessionId,
        @Min(value = 0, message = "금액은 0원 이상이어야 합니다.") int amount,
        @NotNull PaymentMethod method,
        String approvalNo,
        String operatorLoginId,
        String memo
) {
}
