package com.visionai.parking.domain.parking.payment;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.parking.payment.dto.SettleRequest;
import com.visionai.parking.domain.parking.payment.dto.UnpaidResponse;

/** 미정산 조회와 수동 정산 API. */
@RestController
@RequestMapping("/api/v1/parking/settlements")
public class SettlementController {

    private final SettlementService settlementService;

    public SettlementController(SettlementService settlementService) {
        this.settlementService = settlementService;
    }

    /** 미정산 목록. */
    @GetMapping("/unpaid")
    public ApiResponse<List<UnpaidResponse>> unpaid(@RequestParam Long lotId) {
        return ApiResponse.ok(settlementService.unpaidList(lotId));
    }

    /** 수동 정산 처리. */
    @PostMapping
    public ApiResponse<UnpaidResponse> settle(
            @Valid @RequestBody SettleRequest request) {
        return ApiResponse.ok(settlementService.settle(request),
                "정산을 완료했습니다.");
    }
}
