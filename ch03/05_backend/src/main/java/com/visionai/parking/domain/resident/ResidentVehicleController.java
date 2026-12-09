package com.visionai.parking.domain.resident;

import java.util.List;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.resident.dto.VehicleRegisterCommand;
import com.visionai.parking.domain.resident.dto.VehicleResponse;
import com.visionai.parking.security.AppUserDetails;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 입주민 차량 등록 API. */
@RestController
@RequestMapping("/api/v1/vehicles")
@PreAuthorize("hasAnyRole('RESIDENT', 'STAFF', 'ADMIN')")
public class ResidentVehicleController {

    private final ResidentVehicleService service;

    public ResidentVehicleController(ResidentVehicleService service) {
        this.service = service;
    }

    @GetMapping("/me")
    public ApiResponse<List<VehicleResponse>> mine(
            @AuthenticationPrincipal AppUserDetails user) {
        return ApiResponse.ok(service.listMine(user));
    }

    @PostMapping
    public ApiResponse<VehicleResponse> register(
            @AuthenticationPrincipal AppUserDetails user,
            @Valid @RequestBody VehicleRegisterCommand command) {
        return ApiResponse.ok(service.register(user, command), "차량을 등록했습니다.");
    }

    @PatchMapping("/{vehicleId}")
    public ApiResponse<VehicleResponse> changeInfo(
            @AuthenticationPrincipal AppUserDetails user,
            @PathVariable Long vehicleId,
            @Valid @RequestBody VehicleRegisterCommand command) {
        return ApiResponse.ok(service.changeInfo(user, vehicleId,
                command.modelName(), command.color()), "차량 정보를 바꿨습니다.");
    }

    @DeleteMapping("/{vehicleId}")
    public ApiResponse<VehicleResponse> remove(
            @AuthenticationPrincipal AppUserDetails user,
            @PathVariable Long vehicleId) {
        return ApiResponse.ok(service.remove(user, vehicleId), "차량 등록을 해제했습니다.");
    }
}
