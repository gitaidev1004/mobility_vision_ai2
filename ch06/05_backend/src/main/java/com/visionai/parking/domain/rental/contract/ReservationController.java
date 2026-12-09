package com.visionai.parking.domain.rental.contract;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.rental.contract.dto.ContractResponse;
import com.visionai.parking.domain.rental.contract.dto.ReservationRequest;

/**
 * 예약·계약 API.
 *
 * <p>예약과 계약이 한 테이블이므로 API 도 하나로 둔다. 목록은 상태로 거른다.
 * {@code /reservations?status=RESERVED} 가 예약 목록이고, 같은 경로에
 * {@code status=PICKED_UP} 을 주면 대여 중 목록이 된다.</p>
 */
@RestController
@RequestMapping("/api/v1/rental/contracts")
public class ReservationController {

    private final RentalContractService service;

    public ReservationController(RentalContractService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResponse<ContractResponse> reserve(
            @Valid @RequestBody ReservationRequest request) {
        return ApiResponse.ok(service.reserve(request), "예약을 등록했습니다.");
    }

    @GetMapping
    public ApiResponse<List<ContractResponse>> list(
            @RequestParam(defaultValue = "RESERVED") ContractStatus status) {
        return ApiResponse.ok(service.findByStatus(status));
    }

    @GetMapping("/overdue")
    public ApiResponse<List<ContractResponse>> overdue() {
        return ApiResponse.ok(service.findOverdue());
    }

    @GetMapping("/{contractNo}")
    public ApiResponse<ContractResponse> detail(@PathVariable String contractNo) {
        return ApiResponse.ok(service.detail(contractNo));
    }

    @PostMapping("/{contractNo}/cancel")
    public ApiResponse<ContractResponse> cancel(@PathVariable String contractNo,
                                                @RequestBody Map<String, String> body) {
        return ApiResponse.ok(service.cancel(contractNo,
                body.getOrDefault("reason", "사유 미기재")), "예약을 취소했습니다.");
    }

    @PostMapping("/{contractNo}/close")
    public ApiResponse<ContractResponse> close(@PathVariable String contractNo) {
        return ApiResponse.ok(service.close(contractNo), "계약을 종료했습니다.");
    }
}
