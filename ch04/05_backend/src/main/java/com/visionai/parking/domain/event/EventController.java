package com.visionai.parking.domain.event;

import com.visionai.parking.common.ApiResponse;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 차단기에서 올라오는 입·출차 이벤트를 받는다. */
@RestController
@RequestMapping("/api/v1/lots/{lotId}/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @PostMapping("/entry")
    public ApiResponse<Long> entry(@PathVariable Long lotId,
                                   @RequestParam String plateNumber,
                                   @RequestParam(required = false) BigDecimal confidence,
                                   @RequestParam(defaultValue = "GATE-IN-1") String gateCode) {
        EntryExitEvent event = eventService.recordEntry(
                lotId, plateNumber, OffsetDateTime.now(), gateCode, confidence);
        return ApiResponse.ok(event.getId(),
                "입차를 기록했다. 주차면은 다음 스캔이 찾아 준다.");
    }

    @PostMapping("/exit")
    public ApiResponse<Long> exit(@PathVariable Long lotId,
                                  @RequestParam String plateNumber,
                                  @RequestParam(required = false) BigDecimal confidence,
                                  @RequestParam(defaultValue = "GATE-OUT-1") String gateCode) {
        EntryExitEvent event = eventService.recordExit(
                lotId, plateNumber, OffsetDateTime.now(), gateCode, confidence);
        return ApiResponse.ok(event.getId(), "출차를 기록했다.");
    }

    /** 점유 판정이 찾아 준 면을 입차 기록에 이어 붙인다. */
    @PostMapping("/match")
    public ApiResponse<Boolean> match(@PathVariable Long lotId,
                                      @RequestParam String plateNumber,
                                      @RequestParam String slotCode) {
        boolean matched = eventService.matchSlot(lotId, plateNumber, slotCode);
        return ApiResponse.ok(matched, matched
                ? "입차 기록에 주차면을 이어 붙였다."
                : "이어 붙일 입차 기록을 찾지 못했다.");
    }
}
