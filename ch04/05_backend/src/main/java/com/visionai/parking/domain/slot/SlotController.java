package com.visionai.parking.domain.slot;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.slot.dto.SlotRequest;
import com.visionai.parking.domain.slot.dto.SlotResponse;

import jakarta.validation.Valid;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 주차면 등록·좌표 관리 API(4.5 (2)). */
@RestController
@RequestMapping("/api/v1/lots/{lotId}/slots")
public class SlotController {

    private final SlotService slotService;

    public SlotController(SlotService slotService) {
        this.slotService = slotService;
    }

    @PostMapping
    public ApiResponse<SlotResponse> register(@PathVariable Long lotId,
                                              @Valid @RequestBody SlotRequest request) {
        return ApiResponse.ok(slotService.register(lotId, request),
                "주차면을 등록했다.");
    }

    @GetMapping
    public ApiResponse<List<SlotResponse>> byZone(@PathVariable Long lotId,
                                                  @RequestParam Long zoneId) {
        return ApiResponse.ok(slotService.byZone(zoneId));
    }

    /** 카메라 재보정 뒤 면 좌표를 갈아 끼운다. 상태는 확인 필요로 돌아간다. */
    @PutMapping("/{slotCode}/polygon")
    public ApiResponse<SlotResponse> updatePolygon(
            @PathVariable Long lotId,
            @PathVariable String slotCode,
            @RequestBody List<List<Double>> polygon) {
        return ApiResponse.ok(slotService.updatePolygon(lotId, slotCode, polygon),
                "좌표를 갱신했다. 다음 스캔 3프레임 뒤 상태가 다시 확정된다.");
    }

    /** 면을 지우지 않고 내린다. 지난 이력을 고아로 만들지 않기 위해서다. */
    @DeleteMapping("/{slotCode}")
    public ApiResponse<Void> deactivate(@PathVariable Long lotId,
                                        @PathVariable String slotCode) {
        slotService.deactivate(lotId, slotCode);
        return ApiResponse.ok(null, "주차면을 사용 중지로 내렸다.");
    }
}
