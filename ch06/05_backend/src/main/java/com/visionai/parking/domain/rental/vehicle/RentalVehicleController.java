package com.visionai.parking.domain.rental.vehicle;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.rental.vehicle.dto.VehicleRequest;
import com.visionai.parking.domain.rental.vehicle.dto.VehicleResponse;

/**
 * 렌터카 차량 관리 API.
 */
@RestController
@RequestMapping("/api/v1/rental/vehicles")
public class RentalVehicleController {

    private final RentalVehicleService service;

    public RentalVehicleController(RentalVehicleService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<VehicleResponse>> register(
            @Valid @RequestBody VehicleRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(service.register(request),
                "차량을 등록했습니다."));
    }

    @GetMapping
    public ApiResponse<List<VehicleResponse>> list(
            @RequestParam(defaultValue = "false") boolean availableOnly) {
        return ApiResponse.ok(availableOnly ? service.findAvailable() : service.findAll());
    }

    @GetMapping("/{plateNumber}")
    public ApiResponse<VehicleResponse> detail(@PathVariable String plateNumber) {
        return ApiResponse.ok(service.findByPlate(plateNumber));
    }

    /** 번호가 한 글자만 다른 보유 차량. 확인 요청 화면이 호출한다. */
    @GetMapping("/{plateNumber}/neighbours")
    public ApiResponse<List<VehicleResponse>> neighbours(@PathVariable String plateNumber) {
        return ApiResponse.ok(service.findOneCharNeighbours(plateNumber));
    }
}
