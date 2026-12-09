package com.visionai.parking.domain.parking.session.dto;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.domain.parking.fee.AppliedDiscount;
import com.visionai.parking.domain.parking.fee.FeeBreakdown;
import com.visionai.parking.domain.parking.session.ParkingSession;

/**
 * 출차 전 예상 금액.
 *
 * <p>정산기 화면은 금액 하나만 크게 보여 주지만, 그 아래에 "2시간 10분 ·
 * 기본 5,000원 · 방문 할인 -500원" 같은 내역이 함께 있어야 한다. 금액만
 * 보여 주면 이용자가 납득하지 못하고 창구로 온다.</p>
 */
public record FeePreview(
        Long sessionId,
        String plateNumber,
        OffsetDateTime entryAt,
        OffsetDateTime calculatedAt,
        long parkedMinutes,
        long freeMinutes,
        long chargeableMinutes,
        int dayCount,
        long grossAmount,
        long discountAmount,
        long finalAmount,
        boolean seasonPass,
        List<String> discountNames,
        String summary
) {

    public static FeePreview of(ParkingSession session, FeeBreakdown breakdown,
                                boolean seasonPass) {
        return new FeePreview(
                session.getId(),
                session.getPlateNumber(),
                session.getEntryAt(),
                OffsetDateTime.now(),
                breakdown.parkedMinutes(),
                breakdown.freeMinutes(),
                breakdown.chargeableMinutes(),
                breakdown.dayCount(),
                breakdown.grossAmount(),
                breakdown.discountAmount(),
                breakdown.finalAmount(),
                seasonPass,
                breakdown.discounts().stream()
                        .map(AppliedDiscount::name).toList(),
                breakdown.summary());
    }
}
