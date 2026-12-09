package com.visionai.parking.domain.charging.session;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.charging.dto.ChargingDtos.SessionOpenRequest;
import com.visionai.parking.domain.charging.dto.ChargingDtos.SessionResponse;
import com.visionai.parking.domain.charging.station.ChargerRepository;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;

/** 충전 세션 API. */
@RestController
@RequestMapping("/api/v1/sessions")
public class ChargeSessionController {

    private final ChargeSessionService service;
    private final ChargeSessionRepository sessions;
    private final SessionMeterRepository meters;
    private final ChargerRepository chargers;

    public ChargeSessionController(ChargeSessionService service,
                                   ChargeSessionRepository sessions,
                                   SessionMeterRepository meters,
                                   ChargerRepository chargers) {
        this.service = service;
        this.sessions = sessions;
        this.meters = meters;
        this.chargers = chargers;
    }

    @PostMapping
    public ApiResponse<SessionResponse> open(
            @Valid @RequestBody SessionOpenRequest request) {
        OffsetDateTime now = OffsetDateTime.now();
        ChargeSession session = service.open(request.chargerCode(),
                request.plateNumber(), now);
        return ApiResponse.ok(SessionResponse.of(session, now));
    }

    @GetMapping("/{id}")
    public ApiResponse<SessionResponse> get(@PathVariable Long id) {
        OffsetDateTime now = OffsetDateTime.now();
        return ApiResponse.ok(SessionResponse.of(service.find(id), now));
    }

    @PostMapping("/{id}/close")
    public ApiResponse<SessionResponse> close(
            @PathVariable Long id,
            @RequestParam(defaultValue = "관리자 종료") String reason) {
        OffsetDateTime now = OffsetDateTime.now();
        return ApiResponse.ok(
                SessionResponse.of(service.close(id, now, reason), now),
                "세션을 종료했습니다.");
    }

    /** 종료 보고를 못 받은 세션의 종료 시각을 적산 기록으로 역산한다. */
    @PostMapping("/{id}/infer-end")
    public ApiResponse<SessionResponse> inferEnd(@PathVariable Long id) {
        OffsetDateTime now = OffsetDateTime.now();
        service.inferEndedAt(id);
        return ApiResponse.ok(SessionResponse.of(service.find(id), now),
                "적산 기록으로 종료 시각을 추정했습니다.");
    }

    @GetMapping
    public ApiResponse<List<SessionResponse>> history(
            @RequestParam(required = false) String chargerCode,
            @RequestParam(required = false) String plateNumber,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        OffsetDateTime now = OffsetDateTime.now();
        PageRequest pageable = PageRequest.of(page, size);
        List<ChargeSession> rows;
        if (plateNumber != null) {
            rows = sessions.findByPlateNumberOrderByOpenedAtDesc(plateNumber,
                    pageable).getContent();
        } else if (chargerCode != null) {
            Long chargerId = chargers.findByCode(chargerCode).orElseThrow().id();
            rows = sessions.findByChargerIdOrderByOpenedAtDesc(chargerId,
                    pageable).getContent();
        } else {
            rows = sessions.findAll(pageable).getContent();
        }
        return ApiResponse.ok(rows.stream()
                .map(s -> SessionResponse.of(s, now)).toList());
    }

    /** 적산 추이. 세션 상세 화면의 그래프가 쓴다. */
    @GetMapping("/{id}/meters")
    public ApiResponse<List<SessionMeter>> meterHistory(@PathVariable Long id) {
        return ApiResponse.ok(meters.findBySessionIdOrderBySampledAtDesc(id));
    }
}
