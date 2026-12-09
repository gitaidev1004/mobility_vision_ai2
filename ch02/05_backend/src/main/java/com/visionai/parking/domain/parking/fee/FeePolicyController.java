package com.visionai.parking.domain.parking.fee;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;

/**
 * 요금 정책 조회·변경 API.
 */
@RestController
@RequestMapping("/api/v1/parking/fee-policies")
public class FeePolicyController {

    /** 미리 계산 표에 쓰는 대표 주차 시간(분). */
    private static final int[] SAMPLE_MINUTES = {10, 30, 60, 120, 240, 480, 1440};

    private final FeeService feeService;

    public FeePolicyController(FeeService feeService) {
        this.feeService = feeService;
    }

    /** 현재 활성 정책. */
    @GetMapping("/active")
    public ApiResponse<FeePolicy> active(@RequestParam Long lotId) {
        return ApiResponse.ok(feeService.activePolicy(lotId));
    }

    /**
     * 정책을 바꾸기 전에 대표 구간 금액을 미리 계산한다.
     *
     * <p>저장하지 않고 계산만 하므로 GET 이 어울리지만, 정책 값 여섯 개를
     * 쿼리 문자열로 넘기면 읽기 어렵다. 여기서는 요청 본문을 받되 아무것도
     * 바꾸지 않는 PUT 대신 조회 전용 경로를 따로 둔다.</p>
     */
    @PutMapping("/simulate")
    public ApiResponse<List<long[]>> simulate(@Valid @RequestBody FeePolicyRequest request) {
        return ApiResponse.ok(
                feeService.simulate(request.toPolicy(), SAMPLE_MINUTES));
    }

    /** 정책 교체. 기존 정책은 비활성으로 내려 기록을 남긴다. */
    @PutMapping
    public ApiResponse<FeePolicy> replace(@RequestParam Long lotId,
                                          @Valid @RequestBody FeePolicyRequest request) {
        FeePolicyEntity saved = feeService.replacePolicy(
                lotId, request.policyName(), request.toPolicy());
        return ApiResponse.ok(saved.toPolicy(), "요금 정책을 변경했습니다.");
    }

    /** 요금 정책 요청 본문. */
    public record FeePolicyRequest(
            String policyName,
            @Min(0) int baseMinutes,
            @Min(0) int baseFee,
            @Min(1) int unitMinutes,
            @Min(0) int unitFee,
            @Min(0) int dailyCap,
            @Min(0) int freeMinutes
    ) {
        public FeePolicy toPolicy() {
            return new FeePolicy(baseMinutes, baseFee, unitMinutes, unitFee,
                    dailyCap, freeMinutes);
        }
    }
}
