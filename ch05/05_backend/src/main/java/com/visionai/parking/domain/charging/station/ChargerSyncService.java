package com.visionai.parking.domain.charging.station;

import com.visionai.parking.ai.ChargerApiClient;
import com.visionai.parking.ai.ChargerStatusDto;
import com.visionai.parking.domain.charging.overstay.OverstayService;
import com.visionai.parking.domain.charging.session.ChargeSession;
import com.visionai.parking.domain.charging.session.ChargeSessionRepository;
import com.visionai.parking.domain.charging.session.ChargeSessionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * 충전기 상태를 주기적으로 받아 세션에 반영한다.
 *
 * <p>이 서비스의 설계에서 가장 중요한 결정은 **실패를 삼키지 않는 것**
 * 이다. 한 대의 응답이 없어도 나머지는 계속 돌아야 하므로 예외를 잡기는
 * 하지만, 잡은 뒤에 반드시 기록한다. 기록하지 않으면 그 구역은 그냥
 * '아무 일 없었던 것'이 되고, 몇 시간 뒤 장기 점유를 놓친 이유를 알 수
 * 없게 된다.</p>
 *
 * <p>충전기의 {@code lastOkAt} 을 갱신하는 곳도 여기 한 군데뿐이다. 이
 * 값이 장기 점유 UNKNOWN 판정의 유일한 근거이므로, 여러 곳에서 건드리면
 * 판정의 신뢰가 무너진다.</p>
 */
@Service
public class ChargerSyncService {

    private static final Logger log =
            LoggerFactory.getLogger(ChargerSyncService.class);

    private final ChargerApiClient client;
    private final ChargerRepository chargers;
    private final ChargerPollLogRepository pollLogs;
    private final ChargeSessionRepository sessions;
    private final ChargeSessionService sessionService;
    private final OverstayService overstayService;

    public ChargerSyncService(ChargerApiClient client,
                              ChargerRepository chargers,
                              ChargerPollLogRepository pollLogs,
                              ChargeSessionRepository sessions,
                              ChargeSessionService sessionService,
                              OverstayService overstayService) {
        this.client = client;
        this.chargers = chargers;
        this.pollLogs = pollLogs;
        this.sessions = sessions;
        this.sessionService = sessionService;
        this.overstayService = overstayService;
    }

    /** 충전기 전체를 한 바퀴 돈다. 한 대의 실패가 나머지를 막지 않는다. */
    @Transactional
    public SyncReport syncAll(OffsetDateTime now) {
        int ok = 0;
        int failed = 0;
        for (Charger charger : chargers.findAll()) {
            if (syncOne(charger, now)) {
                ok++;
            } else {
                failed++;
            }
        }
        overstayService.judgeAll(now);
        SyncReport report = new SyncReport(now, ok, failed);
        if (failed > 0) {
            log.warn("충전기 동기화 {}", report.summary());
        }
        return report;
    }

    /**
     * 충전기 한 대를 동기화한다.
     *
     * @return 성공 여부
     */
    @Transactional
    public boolean syncOne(Charger charger, OffsetDateTime now) {
        long startedNanos = System.nanoTime();
        ChargerStatusDto status;
        try {
            status = client.status(charger.code());
        } catch (ChargerApiClient.ChargerTimeoutException exc) {
            pollLogs.save(ChargerPollLog.failed(charger, now,
                    ChargerPollLog.Outcome.TIMEOUT, exc.retries(),
                    exc.getMessage()));
            charger.markUnreachable();
            sessionService.markUnknownFor(charger);
            return false;
        } catch (ChargerApiClient.ChargerApiException exc) {
            pollLogs.save(ChargerPollLog.failed(charger, now,
                    ChargerPollLog.Outcome.UNAVAILABLE, exc.retries(),
                    exc.getMessage()));
            charger.markUnreachable();
            sessionService.markUnknownFor(charger);
            return false;
        }

        int latencyMs = (int) ((System.nanoTime() - startedNanos) / 1_000_000L);
        ChargerState reported = ChargerState.of(status.state());

        try {
            charger.applyReportedState(reported, now);
        } catch (Charger.IllegalChargerTransition exc) {
            // 전이표를 어긴 보고는 기록만 하고 상태는 그대로 둔다.
            // 다음 주기에 올바른 보고가 오면 자연히 맞춰진다.
            log.warn("전이 위반 보고 무시: {}", exc.getMessage());
            pollLogs.save(ChargerPollLog.failed(charger, now,
                    ChargerPollLog.Outcome.REJECTED, 0, exc.getMessage()));
            return false;
        }

        pollLogs.save(ChargerPollLog.ok(charger, now, reported, latencyMs, 0));
        applyToSession(charger, status, reported, now);
        return true;
    }

    /** 받은 상태를 세션에 반영한다. 세션이 없으면 필요한 경우에만 연다. */
    private void applyToSession(Charger charger, ChargerStatusDto status,
                                ChargerState reported, OffsetDateTime now) {
        Optional<ChargeSession> active =
                sessions.findActiveByChargerId(charger.id());

        if (reported == ChargerState.AVAILABLE) {
            active.ifPresent(session -> sessionService.close(session.id(),
                    status.unpluggedAt() != null ? status.unpluggedAt() : now,
                    "커넥터 분리"));
            return;
        }

        ChargeSession session = active.orElseGet(() ->
                sessionService.open(charger.code(), status.plate(), now));

        switch (reported) {
            case CHARGING -> {
                sessionService.start(session.id(),
                        status.startedAt() != null ? status.startedAt() : now);
                sessionService.recordMeter(session.id(), now, status.energyWh(),
                        BigDecimal.valueOf(status.currentA()),
                        status.socPercent());
            }
            case FINISHING -> {
                sessionService.finish(session.id(),
                        status.endedAt() != null ? status.endedAt() : now,
                        status.energyWh(), status.socPercent());
                sessionService.recordMeter(session.id(), now, status.energyWh(),
                        BigDecimal.ZERO, status.socPercent());
            }
            case FAULTED -> session.markError(
                    "충전기 오류: " + status.faultCode());
            default -> sessionService.recordMeter(session.id(), now,
                    status.energyWh(), BigDecimal.valueOf(status.currentA()),
                    status.socPercent());
        }
    }

    /** 한 바퀴의 결과. */
    public record SyncReport(OffsetDateTime at, int ok, int failed) {
        public String summary() {
            return String.format("%s 성공 %d · 실패 %d", at, ok, failed);
        }
    }
}
