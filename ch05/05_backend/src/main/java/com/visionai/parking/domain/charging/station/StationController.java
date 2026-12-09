package com.visionai.parking.domain.charging.station;

import com.visionai.parking.common.ApiResponse;
import com.visionai.parking.domain.charging.dto.ChargingDtos.ChargerCardResponse;
import com.visionai.parking.domain.charging.overstay.OverstayJudgement;
import com.visionai.parking.domain.charging.overstay.OverstayJudgementRepository;
import com.visionai.parking.domain.charging.session.ChargeSession;
import com.visionai.parking.domain.charging.session.ChargeSessionRepository;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 충전소·충전기 조회 API.
 *
 * <p>대시보드가 5초마다 부르는 경로가 여기 있다. 그래서 질의 횟수에
 * 민감하다. 충전기마다 세션과 판정을 따로 조회하면 6대 기준 13번의
 * 질의가 나가고, 5초마다면 분당 156번이다. 세 번의 일괄 조회로 끝내고
 * 메모리에서 묶는다.</p>
 */
@RestController
@RequestMapping("/api/v1/stations")
public class StationController {

    private final StationRepository stations;
    private final ChargerRepository chargers;
    private final ChargeSessionRepository sessions;
    private final OverstayJudgementRepository judgements;
    private final ChargerSyncService syncService;

    public StationController(StationRepository stations,
                             ChargerRepository chargers,
                             ChargeSessionRepository sessions,
                             OverstayJudgementRepository judgements,
                             ChargerSyncService syncService) {
        this.stations = stations;
        this.chargers = chargers;
        this.sessions = sessions;
        this.judgements = judgements;
        this.syncService = syncService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list() {
        List<Map<String, Object>> rows = stations.findAllWithChargers().stream()
                .map(s -> Map.<String, Object>of(
                        "stationCode", s.code(),
                        "name", s.name(),
                        "address", s.address(),
                        "chargerCount", s.chargers().size()))
                .toList();
        return ApiResponse.ok(rows);
    }

    /** 대시보드 한 판. 충전기 카드 전부를 한 번에 돌려준다. */
    @GetMapping("/{stationCode}/dashboard")
    public ApiResponse<List<ChargerCardResponse>> dashboard(
            @PathVariable String stationCode) {
        OffsetDateTime now = OffsetDateTime.now();
        ChargingStation station = stations.findByCode(stationCode).orElseThrow();
        List<Charger> list = chargers.findByStationIdOrderByBayCode(station.id());

        // 세션과 판정을 각각 한 번만 조회해 충전기별로 묶는다.
        Map<Long, ChargeSession> byCharger = list.stream()
                .map(c -> sessions.findActiveByChargerId(c.id()).orElse(null))
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toMap(s -> s.charger().id(),
                        Function.identity(), (a, b) -> a));
        Map<Long, OverstayJudgement> judgementByCharger =
                judgements.findLatestPerCharger().stream()
                        .collect(Collectors.toMap(j -> j.charger().id(),
                                Function.identity(), (a, b) -> a));

        List<ChargerCardResponse> cards = list.stream()
                .map(c -> ChargerCardResponse.of(c, byCharger.get(c.id()),
                        judgementByCharger.get(c.id()), now))
                .toList();
        return ApiResponse.ok(cards);
    }

    /** 응답이 끊긴 충전기 목록. 화면 위쪽 배너가 쓴다. */
    @GetMapping("/stale-chargers")
    public ApiResponse<List<Map<String, Object>>> stale(
            @RequestParam(defaultValue = "10") int minutes) {
        OffsetDateTime now = OffsetDateTime.now();
        List<Map<String, Object>> rows =
                chargers.findStale(now.minusMinutes(minutes)).stream()
                        .map(c -> Map.<String, Object>of(
                                "chargerCode", c.code(),
                                "state", c.state().name(),
                                "gapSeconds", c.dataGapSeconds(now)))
                        .toList();
        return ApiResponse.ok(rows);
    }

    /** 관리자가 "지금 새로고침"을 눌렀을 때. */
    @PostMapping("/sync")
    public ApiResponse<ChargerSyncService.SyncReport> sync() {
        return ApiResponse.ok(syncService.syncAll(OffsetDateTime.now()));
    }
}
