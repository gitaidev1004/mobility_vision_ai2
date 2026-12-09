package com.visionai.parking.domain.charging.reservation;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.charging.dto.ChargingDtos.ReservationCreateRequest;
import com.visionai.parking.domain.charging.dto.ChargingDtos.ReservationResponse;
import com.visionai.parking.domain.charging.station.ChargerRepository;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** 충전 예약 API. */
@RestController
@RequestMapping("/api/v1/reservations")
public class ReservationController {

    private final ReservationService service;
    private final ChargerRepository chargers;

    public ReservationController(ReservationService service,
                                 ChargerRepository chargers) {
        this.service = service;
        this.chargers = chargers;
    }

    @PostMapping
    public ApiResponse<ReservationResponse> create(
            @Valid @RequestBody ReservationCreateRequest request) {
        Reservation saved = service.create(request.chargerCode(),
                request.plateNumber(), request.reservedFrom(),
                request.reservedTo(), OffsetDateTime.now());
        return ApiResponse.ok(ReservationResponse.of(saved),
                "예약을 등록했습니다.");
    }

    @GetMapping
    public ApiResponse<List<ReservationResponse>> byCharger(
            @RequestParam String chargerCode) {
        Long chargerId = chargers.findByCode(chargerCode).orElseThrow().id();
        List<ReservationResponse> rows = service.byCharger(chargerId).stream()
                .map(ReservationResponse::of).toList();
        return ApiResponse.ok(rows);
    }

    @PostMapping("/{id}/confirm")
    public ApiResponse<ReservationResponse> confirm(@PathVariable Long id) {
        return ApiResponse.ok(ReservationResponse.of(service.confirm(id)));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<ReservationResponse> cancel(
            @PathVariable Long id,
            @RequestParam(defaultValue = "이용자 요청") String reason) {
        Reservation cancelled =
                service.cancel(id, OffsetDateTime.now(), reason);
        return ApiResponse.ok(ReservationResponse.of(cancelled),
                "예약을 취소했습니다.");
    }

    /**
     * 인식된 차량과 예약을 대조한다.
     *
     * <p>조회 전용이다. 이 경로가 예약을 ARRIVED 로 바꾸지 않는 것이
     * 중요하다. 번호 인식이 한 글자 틀렸을 때 남의 예약이 소진되는
     * 사고를 막으려면, 상태 변경은 세션을 열 때 한 번만 일어나야 한다.</p>
     */
    @GetMapping("/match")
    public ApiResponse<Map<String, Object>> match(
            @RequestParam String chargerCode,
            @RequestParam String plateNumber) {
        Long chargerId = chargers.findByCode(chargerCode).orElseThrow().id();
        ReservationService.ArrivalMatch match =
                service.matchArrival(chargerId, plateNumber,
                        OffsetDateTime.now());
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("state", match.state().name());
        body.put("stateLabel", match.state().label());
        body.put("matched", match.matched());
        body.put("reservation", match.reservation() == null ? null
                : ReservationResponse.of(match.reservation()));
        return ApiResponse.ok(body);
    }
}
