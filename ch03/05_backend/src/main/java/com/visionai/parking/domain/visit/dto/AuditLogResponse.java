package com.visionai.parking.domain.visit.dto;

import java.time.OffsetDateTime;

import com.visionai.parking.domain.visit.AuditAction;
import com.visionai.parking.domain.visit.VisitAuditLog;

/** 감사 로그 응답. */
public record AuditLogResponse(
        Long auditId, AuditAction action, String actionLabel, String targetType,
        Long targetId, Long actorId, String actorRole, String beforeValue,
        String afterValue, String note, OffsetDateTime createdAt) {

    public static AuditLogResponse from(VisitAuditLog log) {
        return new AuditLogResponse(log.getId(), log.getAction(),
                log.getAction().label(), log.getTargetType(), log.getTargetId(),
                log.getActorId(), log.getActorRole(), log.getBeforeValue(),
                log.getAfterValue(), log.getNote(), log.getCreatedAt());
    }
}
