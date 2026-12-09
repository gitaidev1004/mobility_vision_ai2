package com.visionai.parking.domain.charging.overstay;

import com.visionai.parking.domain.charging.occupancy.OverstayVerdict;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.charging.dto.ChargingDtos.ConfirmRequest;
import com.visionai.parking.domain.charging.dto.ChargingDtos.OverstayResponse;
import com.visionai.parking.domain.charging.dto.ChargingDtos.VerdictStatResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 장기 점유 조회·확정 API.
 *
 * <p>후보 목록과 확인 목록을 다른 경로로 나눴다. 화면에서 섞어 보이면
 * 담당자가 UNKNOWN 을 후보로 착각해 과태료를 매긴다. 경로부터 갈라
 * 두면 그 실수를 구조적으로 막을 수 있다.</p>
 */
@RestController
@RequestMapping("/api/v1/overstay")
public class OverstayController {

    private final OverstayService service;
    private final OverstayJudgementRepository judgements;

    public OverstayController(OverstayService service,
                              OverstayJudgementRepository judgements) {
        this.service = service;
        this.judgements = judgements;
    }

    /** 장기 점유 후보와 확정 건. 과태료 대상이다. */
    @GetMapping("/candidates")
    public ApiResponse<List<OverstayResponse>> candidates(
            @RequestParam(defaultValue = "24") int hours) {
        List<OverstayResponse> rows = service
                .candidates(OffsetDateTime.now().minusHours(hours)).stream()
                .map(OverstayResponse::of).toList();
        return ApiResponse.ok(rows);
    }

    /** 확인이 필요한 건. 과태료 대상이 아니다. */
    @GetMapping("/review")
    public ApiResponse<List<OverstayResponse>> review(
            @RequestParam(defaultValue = "24") int hours) {
        List<OverstayResponse> rows = service
                .needingReview(OffsetDateTime.now().minusHours(hours)).stream()
                .map(OverstayResponse::of).toList();
        return ApiResponse.ok(rows);
    }

    /** 세션 한 건의 판정 이력. 민원 대응의 근거가 된다. */
    @GetMapping("/sessions/{sessionId}/history")
    public ApiResponse<List<OverstayResponse>> history(
            @PathVariable Long sessionId) {
        List<OverstayResponse> rows =
                judgements.findBySessionIdOrderByJudgedAtAsc(sessionId).stream()
                        .map(OverstayResponse::of).toList();
        return ApiResponse.ok(rows);
    }

    /** 관리자 확정. 여기서만 CONFIRMED 가 된다. */
    @PostMapping("/sessions/{sessionId}/confirm")
    public ApiResponse<OverstayResponse> confirm(
            @PathVariable Long sessionId,
            @Valid @RequestBody ConfirmRequest request) {
        OverstayJudgement saved = service.confirm(sessionId,
                OffsetDateTime.now(), request.adminId());
        return ApiResponse.ok(OverstayResponse.of(saved),
                "장기 점유를 확정했습니다.");
    }

    /** 판정값 분포. 통계 화면이 쓴다. */
    @GetMapping("/stats")
    public ApiResponse<List<VerdictStatResponse>> stats(
            @RequestParam(defaultValue = "7") int days) {
        OffsetDateTime now = OffsetDateTime.now();
        List<VerdictStatResponse> rows =
                judgements.summarize(now.minusDays(days), now).stream()
                        .map(row -> new VerdictStatResponse(
                                ((OverstayVerdict) row[0]).name(),
                                ((OverstayVerdict) row[0]).label(),
                                (Long) row[1],
                                ((Number) row[2]).longValue()))
                        .toList();
        return ApiResponse.ok(rows);
    }
}
