package com.visionai.parking.domain.rental.contract.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.NotNull;

/**
 * 예약 생성 요청.
 *
 * @param vehicleId  차량 식별자
 * @param customerId 고객 식별자
 * @param rentFrom   대여 시작 시각
 * @param rentTo     대여 종료 시각
 */
public record ReservationRequest(@NotNull Long vehicleId, @NotNull Long customerId,
                                 @NotNull OffsetDateTime rentFrom,
                                 @NotNull OffsetDateTime rentTo) {
}
