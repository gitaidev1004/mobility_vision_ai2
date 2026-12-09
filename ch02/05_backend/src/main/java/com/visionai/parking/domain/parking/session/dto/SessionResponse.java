package com.visionai.parking.domain.parking.session.dto;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.domain.parking.fee.AppliedDiscount;
import com.visionai.parking.domain.parking.fee.FeeBreakdown;
import com.visionai.parking.domain.parking.session.ParkingSession;

/**
 * 주차 세션 응답.
 *
 * <p>엔티티를 그대로 내보내지 않는 이유는 둘이다. 지연 로딩된 연관 객체가
 * 직렬화 중에 끌려 나와 N+1 질의가 생기고, 엔티티 필드를 하나 바꾸면 화면이
 * 조용히 깨진다. DTO 를 거치면 화면이 쓰는 필드가 코드에 명시된다.</p>
 */
public record SessionResponse(
        Long sessionId,
        Long lotId,
        String plateNumber,
        String modelName,
        OffsetDateTime entryAt,
        OffsetDateTime exitAt,
        String status,
        Integer parkedMinutes,
        Integer elapsedMinutes,
        int grossAmount,
        int discountAmount,
        int finalAmount,
        String paymentStatus,
        boolean plateCorrected,
        boolean seasonPass,
        List<String> discountNames,
        String memo
) {

    public static SessionResponse from(ParkingSession session) {
        return from(session, null);
    }

    public static SessionResponse from(ParkingSession session,
                                       FeeBreakdown breakdown) {
        // 열린 세션은 '지금까지 몇 분'을 함께 내려 준다. 화면이 직접 계산하면
        // 브라우저 시계가 틀어진 PC 에서 다른 값이 보인다.
        Integer elapsed = session.getExitAt() == null
                ? (int) Duration.between(session.getEntryAt(),
                        OffsetDateTime.now()).toMinutes()
                : null;

        List<String> names = breakdown == null ? List.of()
                : breakdown.discounts().stream()
                        .map(AppliedDiscount::name).toList();

        return new SessionResponse(
                session.getId(),
                session.getLot() != null ? session.getLot().getId() : null,
                session.getPlateNumber(),
                session.getVehicle() != null
                        ? session.getVehicle().getModelName() : null,
                session.getEntryAt(),
                session.getExitAt(),
                session.getStatus().name(),
                session.getParkedMinutes(),
                elapsed,
                session.getGrossAmount(),
                session.getDiscountAmount(),
                session.getFinalAmount(),
                session.getPaymentStatus().name(),
                session.isPlateCorrected(),
                session.getPassId() != null,
                names,
                session.getMemo());
    }
}
