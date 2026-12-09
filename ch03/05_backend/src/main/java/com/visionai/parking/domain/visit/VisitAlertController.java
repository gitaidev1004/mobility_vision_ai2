package com.visionai.parking.domain.visit;

import java.util.List;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.visit.dto.AlertResponse;
import com.visionai.parking.domain.visit.dto.ResolveCommand;
import com.visionai.parking.security.AppUserDetails;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 미등록 차량·시간 초과 알림 API. 관리사무소 전용이다. */
@RestController
@RequestMapping("/api/v1/alerts")
@PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
public class VisitAlertController {

    private final VisitAlertService alertService;

    public VisitAlertController(VisitAlertService alertService) {
        this.alertService = alertService;
    }

    /** 미처리 알림 목록. */
    @GetMapping
    public ApiResponse<List<AlertResponse>> open(
            @AuthenticationPrincipal AppUserDetails staff) {
        return ApiResponse.ok(alertService.open(staff));
    }

    /** 알림 확인 처리. */
    @PostMapping("/{alertId}/resolve")
    public ApiResponse<AlertResponse> resolve(
            @AuthenticationPrincipal AppUserDetails staff,
            @PathVariable Long alertId,
            @Valid @RequestBody ResolveCommand command) {
        return ApiResponse.ok(alertService.resolve(staff, alertId, command.note()),
                "알림을 확인 처리했습니다.");
    }
}
