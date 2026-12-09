package com.visionai.parking.domain.visit.dto;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.domain.visit.AlertType;
import com.visionai.parking.domain.visit.VisitAlert;

/** 알림 응답. 유사 후보는 화면에서 바로 고를 수 있게 배열로 푼다. */
public record AlertResponse(
        Long alertId, AlertType alertType, String alertLabel, int severity,
        String gateCode, String plateNumber, Long visitId, String message,
        Double detectConfidence, Double ocrConfidence, List<String> candidates,
        boolean resolved, OffsetDateTime createdAt, OffsetDateTime resolvedAt,
        String resolveNote) {

    public static AlertResponse from(VisitAlert alert) {
        List<String> candidates = alert.getCandidates() == null
                || alert.getCandidates().isBlank()
                ? List.of() : List.of(alert.getCandidates().split(","));
        return new AlertResponse(
                alert.getId(), alert.getAlertType(), alert.getAlertType().label(),
                alert.getAlertType().severity(), alert.getGateCode(),
                alert.getPlateNumber(), alert.getVisitId(), alert.getMessage(),
                alert.getDetectConfidence(), alert.getOcrConfidence(), candidates,
                alert.isResolved(), alert.getCreatedAt(), alert.getResolvedAt(),
                alert.getResolveNote());
    }
}
