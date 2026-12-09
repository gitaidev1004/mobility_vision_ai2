package com.visionai.parking.domain.vehicle;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.vehicle.dto.VehicleRequest;
import com.visionai.parking.domain.vehicle.dto.VehicleResponse;

/**
 * 차량 REST API.
 *
 * <p>주소 체계는 /api/v1/vehicles 로 통일한다. 버전을 경로에 넣어 두면
 * 뒷 장에서 응답 형식을 바꿀 때 기존 화면을 깨뜨리지 않고 확장할 수 있다.</p>
 */
@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    /** 차량 등록. 성공 시 201 Created 와 생성된 자원 주소를 함께 돌려준다. */
    @PostMapping
    public ResponseEntity<ApiResponse<VehicleResponse>> register(
            @Valid @RequestBody VehicleRequest request) {
        VehicleResponse saved = vehicleService.register(request);
        return ResponseEntity
                .created(URI.create("/api/v1/vehicles/" + saved.vehicleId()))
                .body(ApiResponse.ok(saved, "차량을 등록했습니다."));
    }

    /** 차량 목록 조회 및 검색. */
    @GetMapping
    public ApiResponse<List<VehicleResponse>> search(
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(vehicleService.search(keyword));
    }

    /** 차량 상세 조회. */
    @GetMapping("/{vehicleId}")
    public ApiResponse<VehicleResponse> findOne(@PathVariable Long vehicleId) {
        return ApiResponse.ok(vehicleService.findById(vehicleId));
    }

    /** 차량번호로 조회. 입차 화면에서 사용한다. */
    @GetMapping("/plate/{plateNumber}")
    public ApiResponse<VehicleResponse> findByPlate(@PathVariable String plateNumber) {
        return ApiResponse.ok(vehicleService.findByPlateNumber(plateNumber));
    }

    /** 차량 정보 수정. */
    @PutMapping("/{vehicleId}")
    public ApiResponse<VehicleResponse> update(
            @PathVariable Long vehicleId,
            @Valid @RequestBody VehicleRequest request) {
        return ApiResponse.ok(vehicleService.update(vehicleId, request),
                "차량 정보를 수정했습니다.");
    }

    /** 차량 등록 해제. */
    @DeleteMapping("/{vehicleId}")
    public ApiResponse<Void> unregister(@PathVariable Long vehicleId) {
        vehicleService.unregister(vehicleId);
        return ApiResponse.ok(null, "차량 등록을 해제했습니다.");
    }
}
