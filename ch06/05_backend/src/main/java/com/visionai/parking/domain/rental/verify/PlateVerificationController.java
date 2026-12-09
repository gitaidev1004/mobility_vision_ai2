package com.visionai.parking.domain.rental.verify;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.rental.verify.dto.VerificationDecision;
import com.visionai.parking.domain.rental.verify.dto.VerificationResponse;

/** 차량번호 확인 요청 API. */
@RestController
@RequestMapping("/api/v1/rental/verifications")
public class PlateVerificationController {

    private final PlateVerificationService service;

    public PlateVerificationController(PlateVerificationService service) {
        this.service = service;
    }

    /** 처리 대기 중인 확인 요청. 대시보드가 10초마다 부른다. */
    @GetMapping("/pending")
    public ApiResponse<List<VerificationResponse>> pending() {
        return ApiResponse.ok(service.pending());
    }

    @GetMapping("/contracts/{contractNo}")
    public ApiResponse<List<VerificationResponse>> history(@PathVariable String contractNo) {
        return ApiResponse.ok(service.historyOf(contractNo));
    }

    @PostMapping("/{id}/approve")
    public ApiResponse<VerificationResponse> approve(
            @PathVariable Long id, @Valid @RequestBody VerificationDecision decision) {
        return ApiResponse.ok(service.approve(id, decision),
                "같은 차량으로 확인했습니다. 인수를 진행할 수 있습니다.");
    }

    @PostMapping("/{id}/reject")
    public ApiResponse<VerificationResponse> reject(
            @PathVariable Long id, @Valid @RequestBody VerificationDecision decision) {
        return ApiResponse.ok(service.reject(id, decision),
                "다른 차량으로 확정했습니다. 인수가 차단됩니다.");
    }
}
