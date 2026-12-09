package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.visit.dto.RejectCommand;
import com.visionai.parking.domain.visit.dto.RescheduleCommand;
import com.visionai.parking.domain.visit.dto.VisitRequestCommand;
import com.visionai.parking.domain.visit.dto.VisitResponse;
import com.visionai.parking.security.AppUserDetails;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 방문 예약 API.
 *
 * <p>{@code @PreAuthorize} 는 '이 기능을 쓸 자격이 있는가'까지만 본다.
 * '이 예약이 내 것인가'는 서비스 계층의 {@link VisitAccessPolicy} 가
 * 본다. 두 검사의 역할이 다르다는 점을 이 컨트롤러가 가장 잘 보여 준다.
 * {@code getOne} 에 붙은 {@code hasAnyRole} 만 믿으면, 입주민 아무나
 * 남의 예약 번호를 넣어 조회할 수 있다.</p>
 */
@RestController
@RequestMapping("/api/v1/visits")
public class VisitReservationController {

    private final VisitReservationService reservationService;
    private final VisitApprovalService approvalService;

    public VisitReservationController(VisitReservationService reservationService,
                                      VisitApprovalService approvalService) {
        this.reservationService = reservationService;
        this.approvalService = approvalService;
    }

    /** 방문 예약 신청. */
    @PostMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'STAFF', 'ADMIN')")
    public ApiResponse<VisitResponse> create(
            @AuthenticationPrincipal AppUserDetails user,
            @Valid @RequestBody VisitRequestCommand command) {
        return ApiResponse.ok(reservationService.create(user, command),
                "방문 예약을 신청했습니다. 관리사무소 승인을 기다려 주세요.");
    }

    /** 예약 목록 조회. 조건은 서비스가 세대로 좁힌다. */
    @GetMapping
    @PreAuthorize("hasAnyRole('RESIDENT', 'STAFF', 'ADMIN')")
    public ApiResponse<List<VisitResponse>> search(
            @AuthenticationPrincipal AppUserDetails user,
            @RequestParam(required = false) Long householdId,
            @RequestParam(required = false) String plateNumber,
            @RequestParam(required = false) VisitStatus status,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        VisitSearchCondition condition =
                new VisitSearchCondition(householdId, plateNumber, status, from, to);
        return ApiResponse.ok(reservationService.search(user, condition));
    }

    /** 예약 상세 조회. 소유권 검사는 서비스 안에서 한다. */
    @GetMapping("/{visitId}")
    @PreAuthorize("hasAnyRole('RESIDENT', 'STAFF', 'ADMIN')")
    public ApiResponse<VisitResponse> getOne(
            @AuthenticationPrincipal AppUserDetails user,
            @PathVariable Long visitId) {
        return ApiResponse.ok(reservationService.get(user, visitId));
    }

    /** 방문 시간 변경. 변경하면 승인은 무효가 된다. */
    @PatchMapping("/{visitId}/schedule")
    @PreAuthorize("hasAnyRole('RESIDENT', 'STAFF', 'ADMIN')")
    public ApiResponse<VisitResponse> reschedule(
            @AuthenticationPrincipal AppUserDetails user,
            @PathVariable Long visitId,
            @Valid @RequestBody RescheduleCommand command) {
        return ApiResponse.ok(
                reservationService.reschedule(user, visitId,
                        command.visitFrom(), command.visitTo()),
                "방문 시간을 바꿨습니다. 승인을 다시 받아야 합니다.");
    }

    /**
     * 예약 취소.
     *
     * <p>DELETE 를 쓰지만 행을 지우지는 않는다. 상태를 CANCELLED 로
     * 바꿀 뿐이다. 취소된 예약도 이력으로 남아야 하고, 같은 시간대에
     * 예약이 몇 번 들어왔다 취소됐는지가 민원 처리에 필요하다.</p>
     */
    @DeleteMapping("/{visitId}")
    @PreAuthorize("hasAnyRole('RESIDENT', 'STAFF', 'ADMIN')")
    public ApiResponse<VisitResponse> cancel(
            @AuthenticationPrincipal AppUserDetails user,
            @PathVariable Long visitId) {
        return ApiResponse.ok(reservationService.cancel(user, visitId),
                "방문 예약을 취소했습니다.");
    }

    /** 승인 대기 목록. 관리사무소 전용. */
    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ApiResponse<List<VisitResponse>> pending(
            @AuthenticationPrincipal AppUserDetails staff) {
        return ApiResponse.ok(approvalService.pending(staff));
    }

    @PostMapping("/{visitId}/approve")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ApiResponse<VisitResponse> approve(
            @AuthenticationPrincipal AppUserDetails staff,
            @PathVariable Long visitId) {
        return ApiResponse.ok(approvalService.approve(staff, visitId),
                "방문 예약을 승인했습니다.");
    }

    @PostMapping("/{visitId}/reject")
    @PreAuthorize("hasAnyRole('STAFF', 'ADMIN')")
    public ApiResponse<VisitResponse> reject(
            @AuthenticationPrincipal AppUserDetails staff,
            @PathVariable Long visitId,
            @Valid @RequestBody RejectCommand command) {
        return ApiResponse.ok(approvalService.reject(staff, visitId, command.reason()),
                "방문 예약을 반려했습니다.");
    }
}
