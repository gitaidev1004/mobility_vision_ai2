package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.visit.dto.AuditLogResponse;
import com.visionai.parking.domain.visit.dto.VisitResponse;
import com.visionai.parking.security.AppUserDetails;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 방문 이력 조회 API.
 *
 * <p>목록 조회와 이력 조회를 다른 컨트롤러로 나눈 이유는 기간 조건
 * 때문이다. 예약 목록은 '앞으로의 일정'을 보고 이력은 '지난 기록'을
 * 본다. 기본 정렬과 기본 기간이 반대라 한 경로에 넣으면 조건이 없을 때의
 * 동작을 정할 수 없다.</p>
 */
@RestController
@RequestMapping("/api/v1/visit-history")
public class VisitHistoryController {

    private final VisitReservationService reservationService;
    private final VisitAuditService auditService;

    public VisitHistoryController(VisitReservationService reservationService,
                                  VisitAuditService auditService) {
        this.reservationService = reservationService;
        this.auditService = auditService;
    }

    /** 기간별 방문 이력. 기간을 주지 않으면 최근 30일을 본다. */
    @GetMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'STAFF', 'ADMIN')")
    public ApiResponse<List<VisitResponse>> history(
            @AuthenticationPrincipal AppUserDetails user,
            @RequestParam(required = false) String plateNumber,
            @RequestParam(required = false) VisitStatus status,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        OffsetDateTime now = OffsetDateTime.now();
        VisitSearchCondition condition = new VisitSearchCondition(
                null, plateNumber, status,
                from == null ? now.minusDays(30) : from,
                to == null ? now.plusDays(1) : to);
        return ApiResponse.ok(reservationService.search(user, condition));
    }

    /** 예약 한 건의 변경 내역. 승인·반려·시간 변경이 모두 보인다. */
    @GetMapping("/{visitId}/audit")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ApiResponse<List<AuditLogResponse>> audit(@PathVariable Long visitId) {
        return ApiResponse.ok(auditService.historyOf("VISIT", visitId).stream()
                .map(AuditLogResponse::from).toList());
    }
}
