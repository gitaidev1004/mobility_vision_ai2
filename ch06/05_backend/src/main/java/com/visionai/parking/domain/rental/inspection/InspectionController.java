package com.visionai.parking.domain.rental.inspection;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.dto.InspectionDiffResponse;
import com.visionai.parking.domain.rental.inspection.dto.InspectionRequest;
import com.visionai.parking.domain.rental.inspection.dto.InspectionResponse;

/** 차량 점검 API. */
@RestController
@RequestMapping("/api/v1/rental/contracts/{contractNo}/inspections")
public class InspectionController {

    private final InspectionService service;

    public InspectionController(InspectionService service) {
        this.service = service;
    }

    @PostMapping("/pickup")
    public ApiResponse<InspectionResponse> registerPickup(
            @PathVariable String contractNo,
            @Valid @RequestBody InspectionRequest request) {
        return ApiResponse.ok(service.register(contractNo, HandoverType.PICKUP, request),
                "인수 점검을 등록했습니다.");
    }

    @PostMapping("/return")
    public ApiResponse<InspectionResponse> registerReturn(
            @PathVariable String contractNo,
            @Valid @RequestBody InspectionRequest request) {
        return ApiResponse.ok(service.register(contractNo, HandoverType.RETURN, request),
                "반납 점검을 등록했습니다.");
    }

    @GetMapping
    public ApiResponse<List<InspectionResponse>> history(@PathVariable String contractNo) {
        return ApiResponse.ok(service.historyOf(contractNo));
    }

    @GetMapping("/{type}")
    public ApiResponse<InspectionResponse> detail(@PathVariable String contractNo,
                                                  @PathVariable HandoverType type) {
        return ApiResponse.ok(service.find(contractNo, type));
    }

    /** 인수와 반납의 차이. 반납 화면과 확인서가 함께 쓴다. */
    @GetMapping("/diff")
    public ApiResponse<InspectionDiffResponse> diff(@PathVariable String contractNo) {
        return ApiResponse.ok(service.compare(contractNo));
    }
}
