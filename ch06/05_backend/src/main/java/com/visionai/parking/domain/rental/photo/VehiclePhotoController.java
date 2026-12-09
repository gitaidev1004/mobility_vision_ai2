package com.visionai.parking.domain.rental.photo;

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
import com.visionai.parking.domain.rental.handover.HandoverType;
import com.visionai.parking.domain.rental.inspection.InspectionItem;
import com.visionai.parking.domain.rental.photo.dto.PhotoRegisterRequest;
import com.visionai.parking.domain.rental.photo.dto.PhotoResponse;

/** 차량 사진 API. */
@RestController
@RequestMapping("/api/v1/rental/contracts/{contractNo}/photos")
public class VehiclePhotoController {

    private final VehiclePhotoService service;

    public VehiclePhotoController(VehiclePhotoService service) {
        this.service = service;
    }

    /** 업로드용 경로 발급. 화면은 이 경로로 저장소에 올린 뒤 등록 API 를 부른다. */
    @GetMapping("/path")
    public ApiResponse<Map<String, String>> issuePath(@PathVariable String contractNo,
                                                      @RequestParam HandoverType type,
                                                      @RequestParam InspectionItem item) {
        return ApiResponse.ok(Map.of("storagePath",
                service.issuePath(contractNo, type, item)));
    }

    @PostMapping
    public ApiResponse<PhotoResponse> register(@PathVariable String contractNo,
                                               @Valid @RequestBody PhotoRegisterRequest request) {
        return ApiResponse.ok(service.register(contractNo, request), "사진을 등록했습니다.");
    }

    @GetMapping
    public ApiResponse<List<PhotoResponse>> list(@PathVariable String contractNo) {
        return ApiResponse.ok(service.findAll(contractNo));
    }

    /** 인수·반납 사진을 항목별로 짝지어 돌려준다. 비교 화면이 쓴다. */
    @GetMapping("/pairs")
    public ApiResponse<Map<InspectionItem, Map<String, List<PhotoResponse>>>> pairs(
            @PathVariable String contractNo) {
        return ApiResponse.ok(service.pairs(contractNo));
    }
}
