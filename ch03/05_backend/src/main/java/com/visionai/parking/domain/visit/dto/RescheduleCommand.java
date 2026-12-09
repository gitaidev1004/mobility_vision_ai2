package com.visionai.parking.domain.visit.dto;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.NotNull;

/** 방문 시간 변경 요청. */
public record RescheduleCommand(
        @NotNull OffsetDateTime visitFrom,
        @NotNull OffsetDateTime visitTo) {
}
