package com.visionai.parking.domain.charging.ev;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.charging.support.ChargingErrorCode;
import com.visionai.parking.domain.vehicle.PlateNumbers;
import jakarta.validation.constraints.NotBlank;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/** 등록 전기차 관리 API. */
@RestController
@RequestMapping("/api/v1/ev-vehicles")
public class EvVehicleController {

    private final EvVehicleRepository vehicles;

    public EvVehicleController(EvVehicleRepository vehicles) {
        this.vehicles = vehicles;
    }

    public record EvVehicleRequest(
            @NotBlank String plateNumber,
            @NotBlank String ownerName,
            String ownerPhone,
            String model,
            BigDecimal batteryKwh,
            String connector,
            EvVehicle.MemberGrade memberGrade
    ) {
    }

    public record EvVehicleResponse(Long vehicleId, String plateNumber,
                                    String ownerName, String model,
                                    String memberGrade, boolean active) {
        static EvVehicleResponse of(EvVehicle v) {
            return new EvVehicleResponse(v.id(), v.plateNumber(), v.ownerName(),
                    v.model(), v.memberGrade().label(), v.active());
        }
    }

    @PostMapping
    @Transactional
    public ApiResponse<EvVehicleResponse> register(
            @RequestBody EvVehicleRequest request) {
        String plate = PlateNumbers.requireValid(request.plateNumber());
        if (vehicles.existsByPlateNumber(plate)) {
            throw new BusinessException(ChargingErrorCode.VEHICLE_NOT_FOUND,
                    "이미 등록된 차량번호입니다: " + plate);
        }
        EvVehicle saved = vehicles.save(new EvVehicle(plate,
                request.ownerName(), request.ownerPhone(), request.model(),
                request.batteryKwh(), request.connector(),
                request.memberGrade()));
        return ApiResponse.ok(EvVehicleResponse.of(saved), "차량을 등록했습니다.");
    }

    /**
     * 명부 전체. AI 서버가 주기적으로 당겨 간다.
     *
     * <p>AI 서버가 요청마다 이 경로를 부르면 안 된다. 명부는 하루에 몇
     * 건 바뀌는데 인식은 분당 수십 번 일어난다. AI 쪽에서 캐시를 들고
     * 몇 분마다 갱신하는 것이 맞다.</p>
     */
    @GetMapping
    public ApiResponse<List<EvVehicleResponse>> list(
            @RequestParam(required = false) String q) {
        List<EvVehicle> rows = (q == null || q.isBlank())
                ? vehicles.findByActiveTrueOrderByPlateNumber()
                : vehicles.findByPlateNumberContainingOrderByPlateNumber(q);
        return ApiResponse.ok(rows.stream().map(EvVehicleResponse::of).toList());
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ApiResponse<Void> deactivate(@PathVariable Long id) {
        vehicles.findById(id).orElseThrow(() -> new BusinessException(
                ChargingErrorCode.VEHICLE_NOT_FOUND)).deactivate();
        return ApiResponse.ok(null, "차량을 비활성화했습니다.");
    }
}
