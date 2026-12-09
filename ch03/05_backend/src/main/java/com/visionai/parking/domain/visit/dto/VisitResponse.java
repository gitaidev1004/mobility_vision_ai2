package com.visionai.parking.domain.visit.dto;

import java.time.OffsetDateTime;

import com.visionai.parking.domain.visit.VisitReservation;
import com.visionai.parking.domain.visit.VisitStatus;
import com.visionai.parking.domain.visit.policy.WindowVerdict;

/**
 * 방문 예약 응답.
 *
 * <p>엔티티를 그대로 돌려주지 않는다. 엔티티에는 version 처럼 바깥이
 * 알 필요 없는 값이 있고, 필드를 하나 추가했을 뿐인데 API 응답이 조용히
 * 바뀌는 일도 막아야 한다. 상태는 코드와 한글 이름을 함께 싣는다.
 * 화면에서 다시 매핑 표를 들고 있지 않아도 되기 때문이다.</p>
 */
public record VisitResponse(
        Long visitId, Long householdId, String plateNumber, String visitorName,
        String purpose, OffsetDateTime visitFrom, OffsetDateTime visitTo,
        VisitStatus status, String statusLabel, OffsetDateTime approvedAt,
        String rejectReason, OffsetDateTime enteredAt, OffsetDateTime exitedAt,
        WindowVerdict entryVerdict, String entryVerdictLabel) {

    public static VisitResponse from(VisitReservation reservation) {
        WindowVerdict verdict = reservation.getEntryVerdict();
        return new VisitResponse(
                reservation.getId(), reservation.getHouseholdId(),
                reservation.getPlateNumber(), reservation.getVisitorName(),
                reservation.getPurpose(), reservation.getVisitFrom(),
                reservation.getVisitTo(), reservation.getStatus(),
                reservation.getStatus().label(), reservation.getApprovedAt(),
                reservation.getRejectReason(), reservation.getEnteredAt(),
                reservation.getExitedAt(), verdict,
                verdict == null ? null : verdict.label());
    }
}
