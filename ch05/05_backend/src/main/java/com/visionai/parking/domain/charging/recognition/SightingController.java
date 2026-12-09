package com.visionai.parking.domain.charging.recognition;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.charging.dto.ChargingDtos.SightingRequest;
import com.visionai.parking.domain.charging.dto.ChargingDtos.SightingResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * AI 서버가 분석 결과를 밀어 넣는 경로.
 *
 * <p>AI 서버가 업무 서버를 부르는 방향이다. 반대로 업무 서버가 영상을
 * 당겨 오게 만들면, 카메라 대수가 늘 때마다 업무 서버의 폴링 부하가
 * 그대로 늘어난다. 밀어 넣는 쪽이 확장에 유리하다.</p>
 */
@RestController
@RequestMapping("/api/v1/sightings")
public class SightingController {

    private final SightingService service;

    public SightingController(SightingService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResponse<SightingResponse> record(
            @Valid @RequestBody SightingRequest request) {
        VehicleSighting saved = service.record(request.chargerCode(),
                request.seenAt(), request.rawText(), request.detectConf(),
                request.ocrConf(), request.cableHint(), request.decision(),
                request.imagePath());
        return ApiResponse.ok(SightingResponse.of(saved));
    }

    /** 확인이 필요한 관측. 오인식·미등록 처리 화면이 쓴다. */
    @GetMapping("/review")
    public ApiResponse<List<SightingResponse>> review(
            @RequestParam(defaultValue = "24") int hours) {
        List<SightingResponse> rows = service
                .needingReview(OffsetDateTime.now().minusHours(hours)).stream()
                .map(SightingResponse::of).toList();
        return ApiResponse.ok(rows);
    }
}
