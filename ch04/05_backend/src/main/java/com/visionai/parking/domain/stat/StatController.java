package com.visionai.parking.domain.stat;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.slot.SlotStatus;
import com.visionai.parking.domain.stat.dto.FloorCongestionResponse;
import com.visionai.parking.domain.stat.dto.HourlyDemandResponse;
import com.visionai.parking.domain.stat.dto.LotSummaryResponse;
import com.visionai.parking.domain.stat.dto.MismatchResponse;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 잔여 공간·혼잡도·수요·불일치 조회 API.
 *
 * <p>안내 화면이 가장 자주 부르는 것은 {@code /summary} 하나다. 층별·종류별을
 * 따로 부르게 하면 호출이 세 번이 되고, 그 사이에 상태가 바뀌어 합이 맞지
 * 않는 화면이 나온다. 한 번에 담아 보내는 쪽이 옳다.</p>
 */
@RestController
@RequestMapping("/api/v1/lots/{lotId}")
public class StatController {

    private final CongestionService congestionService;
    private final DemandService demandService;
    private final MismatchService mismatchService;

    public StatController(CongestionService congestionService,
                          DemandService demandService,
                          MismatchService mismatchService) {
        this.congestionService = congestionService;
        this.demandService = demandService;
        this.mismatchService = mismatchService;
    }

    /** 대시보드 한 화면이 이 응답 하나로 그려진다. */
    @GetMapping("/summary")
    public ApiResponse<LotSummaryResponse> summary(@PathVariable Long lotId) {
        return ApiResponse.ok(congestionService.summary(lotId));
    }

    @GetMapping("/floors")
    public ApiResponse<List<FloorCongestionResponse>> floors(
            @PathVariable Long lotId) {
        return ApiResponse.ok(congestionService.byFloor(lotId));
    }

    /** 층 하나의 하루 추이. 시간대별 차트가 쓴다. */
    @GetMapping("/floors/{floorNo}/trend")
    public ApiResponse<List<FloorCongestionSnap>> trend(
            @PathVariable Long lotId,
            @PathVariable int floorNo,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime to) {
        return ApiResponse.ok(congestionService.trend(lotId, floorNo, from, to));
    }

    @GetMapping("/demand")
    public ApiResponse<List<HourlyDemandResponse>> demand(
            @PathVariable Long lotId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate date) {
        return ApiResponse.ok(demandService.daily(lotId, date));
    }

    /** 집계 표와 원본을 대조한다. 비어 있으면 정합이다. */
    @GetMapping("/demand/verify")
    public ApiResponse<List<Integer>> verifyDemand(
            @PathVariable Long lotId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate date) {
        List<Integer> broken = demandService.verify(lotId, date);
        return ApiResponse.ok(broken, broken.isEmpty()
                ? "집계가 원본과 일치한다."
                : broken.size() + "개 시간대가 원본과 어긋난다.");
    }

    /** 지금 두 숫자를 재서 어긋나면 기록한다. */
    @PostMapping("/mismatch/check")
    public ApiResponse<MismatchResponse> checkMismatch(
            @PathVariable Long lotId) {
        return mismatchService.check(lotId, OffsetDateTime.now())
                .map(result -> ApiResponse.ok(result,
                        "불일치 " + result.delta() + "건을 기록했다."))
                .orElseGet(() -> ApiResponse.ok(null,
                        "면 집계와 입출차 집계가 허용 범위 안이다."));
    }

    /** 점유인데 번호를 못 읽은 면. 불일치의 유력한 범인이다. */
    @GetMapping("/mismatch/suspects")
    public ApiResponse<List<SlotStatus>> suspects(@PathVariable Long lotId) {
        return ApiResponse.ok(mismatchService.suspects(lotId));
    }
}
