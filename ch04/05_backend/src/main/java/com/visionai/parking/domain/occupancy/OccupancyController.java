package com.visionai.parking.domain.occupancy;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.occupancy.dto.ScanAcceptedResponse;
import com.visionai.parking.domain.occupancy.dto.ScanResultRequest;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 분석 결과를 받는 입구.
 *
 * <p>AI 서버가 업무 DB 에 직접 쓰지 않고 이 엔드포인트로 넘긴다. 분석 서버가
 * 업무 표를 건드리기 시작하면 모델을 바꿀 때마다 업무 규칙이 함께 흔들리고,
 * 어느 쪽 변경이 장애를 냈는지 가릴 수 없게 된다.</p>
 */
@RestController
@RequestMapping("/api/v1/occupancy")
public class OccupancyController {

    private final OccupancyService occupancyService;

    public OccupancyController(OccupancyService occupancyService) {
        this.occupancyService = occupancyService;
    }

    /** 스캔 한 건을 받아 면 상태를 갱신한다. 2초마다 카메라 수만큼 들어온다. */
    @PostMapping("/scans")
    public ApiResponse<ScanAcceptedResponse> accept(
            @Valid @RequestBody ScanResultRequest request) {
        ScanAcceptedResponse result = occupancyService.accept(request);
        return ApiResponse.ok(result,
                result.changedSlots().isEmpty()
                        ? "스캔을 반영했다. 상태 변경은 없다."
                        : "스캔을 반영했다. " + result.changedSlots().size()
                          + "면의 상태가 바뀌었다.");
    }

    /**
     * 구역의 확정 상태를 초기화한다.
     *
     * <p>카메라를 옮기거나 면 좌표를 고친 뒤에 부른다. 옛 좌표로 쌓은 연속
     * 프레임 기록을 그대로 두면 새 좌표의 첫 판정이 곧바로 확정돼 버린다.</p>
     */
    @PostMapping("/zones/reset")
    public ApiResponse<Integer> reset(@RequestParam Long zoneId,
                                      @RequestParam(defaultValue = "카메라 재보정")
                                      String reason) {
        int count = occupancyService.resetZone(zoneId, reason);
        return ApiResponse.ok(count, count + "면을 확인 필요 상태로 되돌렸다.");
    }
}
