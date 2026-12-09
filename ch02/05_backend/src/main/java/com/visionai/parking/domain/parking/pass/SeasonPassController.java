package com.visionai.parking.domain.parking.pass;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;

/** 정기권 등록·연장·해지 API. */
@RestController
@RequestMapping("/api/v1/parking/passes")
public class SeasonPassController {

    private final SeasonPassService passService;

    public SeasonPassController(SeasonPassService passService) {
        this.passService = passService;
    }

    @GetMapping
    public ApiResponse<List<PassResponse>> list(@RequestParam Long lotId) {
        return ApiResponse.ok(passService.listOf(lotId).stream()
                .map(PassResponse::from).toList());
    }

    @PostMapping
    public ApiResponse<PassResponse> issue(@RequestParam Long lotId,
                                           @Valid @RequestBody PassRequest request) {
        SeasonPass pass = passService.issue(lotId, request.plateNumber(),
                request.holderName(), request.startsOn(), request.endsOn(),
                request.price());
        return ApiResponse.ok(PassResponse.from(pass), "정기권을 등록했습니다.");
    }

    @PatchMapping("/{passId}/extend")
    public ApiResponse<PassResponse> extend(
            @PathVariable Long passId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endsOn) {
        return ApiResponse.ok(PassResponse.from(passService.extend(passId, endsOn)),
                "정기권 기간을 연장했습니다.");
    }

    @DeleteMapping("/{passId}")
    public ApiResponse<Void> cancel(@PathVariable Long passId,
                                    @RequestParam(defaultValue = "관리자 해지")
                                    String reason) {
        passService.cancel(passId, reason);
        return ApiResponse.ok(null, "정기권을 해지했습니다.");
    }

    /** 정기권 등록 요청. */
    public record PassRequest(
            @NotBlank String plateNumber,
            String holderName,
            @NotNull LocalDate startsOn,
            @NotNull LocalDate endsOn,
            @Min(0) int price
    ) {
    }

    /** 정기권 응답. */
    public record PassResponse(
            Long passId, String plateNumber, String holderName,
            LocalDate startsOn, LocalDate endsOn, String status, int price,
            long remainingDays
    ) {
        public static PassResponse from(SeasonPass pass) {
            long remaining = pass.getEndsOn().toEpochDay()
                    - LocalDate.now().toEpochDay();
            return new PassResponse(pass.getId(), pass.getPlateNumber(),
                    pass.getHolderName(), pass.getStartsOn(), pass.getEndsOn(),
                    pass.getStatus().name(), pass.getPrice(),
                    Math.max(0, remaining));
        }
    }
}
