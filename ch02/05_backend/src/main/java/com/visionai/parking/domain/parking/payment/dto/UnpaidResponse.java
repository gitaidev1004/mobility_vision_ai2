package com.visionai.parking.domain.parking.payment.dto;

import java.time.OffsetDateTime;

import com.visionai.parking.domain.parking.session.ParkingSession;

/**
 * 미정산 내역 한 줄.
 *
 * <p>{@code plateCorrected} 를 같이 내려 주는 이유는, 번호를 손으로 고친
 * 건이 분쟁으로 이어질 확률이 높기 때문이다. 목록에서 표시를 달아 두면
 * 담당자가 그 건부터 확인한다.</p>
 */
public record UnpaidResponse(
        Long sessionId,
        String plateNumber,
        OffsetDateTime entryAt,
        OffsetDateTime exitAt,
        Integer parkedMinutes,
        int grossAmount,
        int discountAmount,
        int finalAmount,
        String paymentStatus,
        boolean plateCorrected,
        String memo
) {

    public static UnpaidResponse from(ParkingSession session) {
        return new UnpaidResponse(
                session.getId(),
                session.getPlateNumber(),
                session.getEntryAt(),
                session.getExitAt(),
                session.getParkedMinutes(),
                session.getGrossAmount(),
                session.getDiscountAmount(),
                session.getFinalAmount(),
                session.getPaymentStatus().name(),
                session.isPlateCorrected(),
                session.getMemo());
    }
}
