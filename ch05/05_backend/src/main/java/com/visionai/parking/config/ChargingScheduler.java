package com.visionai.parking.config;

import com.visionai.parking.domain.charging.reservation.ReservationService;
import com.visionai.parking.domain.charging.station.ChargerSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/**
 * 주기 작업.
 *
 * <p>{@code fixedDelay} 를 쓴다. {@code fixedRate} 를 쓰면 한 바퀴가
 * 주기보다 오래 걸렸을 때 다음 바퀴가 겹쳐 돈다. 충전기 응답이 느려지는
 * 순간이 바로 그런 때이고, 그때 폴링이 겹치면 상황이 더 나빠진다.
 * 앞 바퀴가 끝난 뒤부터 세는 {@code fixedDelay} 가 맞다.</p>
 */
@Component
@EnableScheduling
public class ChargingScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(ChargingScheduler.class);

    private final ChargerSyncService syncService;
    private final ReservationService reservationService;

    public ChargingScheduler(ChargerSyncService syncService,
                             ReservationService reservationService) {
        this.syncService = syncService;
        this.reservationService = reservationService;
    }

    /** 충전기 동기화와 장기 점유 판정. */
    @Scheduled(fixedDelayString = "${charging.sync-delay-ms:60000}")
    public void sync() {
        try {
            syncService.syncAll(OffsetDateTime.now());
        } catch (RuntimeException exc) {
            // 주기 작업에서 예외가 올라가면 스케줄러가 그 작업을 멈춘다.
            // 반드시 여기서 막아야 다음 주기가 돈다.
            log.error("충전기 동기화 실패", exc);
        }
    }

    /** 미도착 예약 정리. */
    @Scheduled(fixedDelayString = "${charging.noshow-delay-ms:600000}")
    public void closeExpiredReservations() {
        try {
            reservationService.closeExpired(OffsetDateTime.now());
        } catch (RuntimeException exc) {
            log.error("미도착 예약 정리 실패", exc);
        }
    }
}
