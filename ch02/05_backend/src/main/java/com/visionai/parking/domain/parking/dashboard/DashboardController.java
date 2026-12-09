package com.visionai.parking.domain.parking.dashboard;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.visionai.parking.common.ApiResponse;

/** 대시보드 요약 API. */
@RestController
@RequestMapping("/api/v1/parking/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    public ApiResponse<DashboardService.DashboardSummary> summary(
            @RequestParam Long lotId) {
        return ApiResponse.ok(dashboardService.summary(lotId));
    }

    @GetMapping("/hourly")
    public ApiResponse<List<Object[]>> hourly(@RequestParam Long lotId) {
        return ApiResponse.ok(dashboardService.hourlyEntries(lotId));
    }
}
