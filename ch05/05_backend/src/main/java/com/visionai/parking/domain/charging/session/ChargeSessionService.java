package com.visionai.parking.domain.charging.session;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.charging.ev.EvVehicle;
import com.visionai.parking.domain.charging.ev.EvVehicleRepository;
import com.visionai.parking.domain.charging.reservation.Reservation;
import com.visionai.parking.domain.charging.reservation.ReservationService;
import com.visionai.parking.domain.charging.station.Charger;
import com.visionai.parking.domain.charging.station.ChargerRepository;
import com.visionai.parking.domain.charging.station.ChargerState;
import com.visionai.parking.domain.charging.support.ChargingErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * 충전 세션 업무.
 *
 * <p>이 서비스가 가장 자주 부딪히는 문제는 '같은 이벤트가 두 번 오는 것'
 * 이다. 충전기 모뎀이 재접속하면 마지막 이벤트를 다시 보낸다. 그래서
 * 모든 메서드를 여러 번 불러도 결과가 같도록 만들었다. 두 번째 호출이
 * 예외를 던지는 대신 조용히 같은 결과를 돌려준다.</p>
 */
@Service
public class ChargeSessionService {

    private static final Logger log =
            LoggerFactory.getLogger(ChargeSessionService.class);
    private static final DateTimeFormatter CODE_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd");

    private final ChargeSessionRepository sessions;
    private final SessionMeterRepository meters;
    private final ChargerRepository chargers;
    private final EvVehicleRepository vehicles;
    private final ReservationService reservationService;

    public ChargeSessionService(ChargeSessionRepository sessions,
                                SessionMeterRepository meters,
                                ChargerRepository chargers,
                                EvVehicleRepository vehicles,
                                ReservationService reservationService) {
        this.sessions = sessions;
        this.meters = meters;
        this.chargers = chargers;
        this.vehicles = vehicles;
        this.reservationService = reservationService;
    }

    /**
     * 세션을 연다. 이미 열려 있으면 그것을 돌려준다.
     *
     * <p>여기가 이 장에서 가장 조심스러운 자리다. 같은 충전기에 세션이
     * 두 개 열리면 체류 시간이 두 갈래로 갈라지고, 어느 쪽으로 과태료를
     * 매겨야 할지 알 수 없게 된다. 애플리케이션에서 한 번 막고, DB 의
     * 부분 유일 인덱스가 한 번 더 막는다.</p>
     */
    @Transactional
    public ChargeSession open(String chargerCode, String plateNumber,
                              OffsetDateTime now) {
        Charger charger = chargers.findByCode(chargerCode).orElseThrow(
                () -> new BusinessException(ChargingErrorCode.CHARGER_NOT_FOUND));

        Optional<ChargeSession> existing =
                sessions.findActiveByChargerId(charger.id());
        if (existing.isPresent()) {
            ChargeSession session = existing.get();
            if (plateNumber == null
                    || plateNumber.equals(session.plateNumber())) {
                // 같은 차의 중복 요청이다. 조용히 기존 세션을 돌려준다.
                return session;
            }
            // 다른 차가 같은 충전기에 세션을 열려 한다. 이것은 진짜 충돌이다.
            throw new BusinessException(ChargingErrorCode.SESSION_ALREADY_OPEN,
                    String.format("%s 에 %s 의 세션이 이미 열려 있습니다.",
                            chargerCode, session.plateNumber()));
        }

        EvVehicle vehicle = plateNumber == null ? null
                : vehicles.findByPlateNumber(plateNumber).orElse(null);
        Reservation reservation = plateNumber == null ? null
                : reservationService.matchArrival(charger.id(), plateNumber, now)
                        .reservation();

        ChargeSession session = new ChargeSession(nextCode(now), charger,
                vehicle, reservation, plateNumber, now);
        try {
            ChargeSession saved = sessions.saveAndFlush(session);
            if (reservation != null) {
                reservationService.markArrived(reservation.id(), now);
            }
            log.info("충전 세션 개시 {} {} {}", saved.code(), chargerCode,
                    plateNumber);
            return saved;
        } catch (DataIntegrityViolationException exc) {
            // 동시에 두 요청이 들어와 DB 인덱스가 잡은 경우.
            log.warn("세션 중복 생성 차단 {}", chargerCode);
            return sessions.findActiveByChargerId(charger.id()).orElseThrow(
                    () -> new BusinessException(
                            ChargingErrorCode.SESSION_ALREADY_OPEN));
        }
    }

    /** 전류가 흐르기 시작했다는 보고. */
    @Transactional
    public ChargeSession start(Long sessionId, OffsetDateTime at) {
        ChargeSession session = find(sessionId);
        if (session.status() == SessionStatus.CHARGING) {
            return session;
        }
        session.start(at);
        return session;
    }

    /**
     * 전류가 멈췄다는 보고. 커넥터는 아직 꽂혀 있다.
     *
     * <p>이 시각이 장기 점유 판정의 기준점이다. 그래서 이미 값이 있으면
     * 덮어쓰지 않는다. 재전송된 이벤트로 기준점이 뒤로 밀리면 체류 시간이
     * 매번 0분으로 초기화되어, 몇 시간을 서 있어도 후보가 되지 않는다.</p>
     */
    @Transactional
    public ChargeSession finish(Long sessionId, OffsetDateTime at,
                                int energyWh, Short soc) {
        ChargeSession session = find(sessionId);
        session.finish(at, energyWh, soc);
        log.info("충전 종료 {} {}Wh (체류 계산 시작)", session.code(), energyWh);
        return session;
    }

    /** 커넥터 분리. 세션을 닫고 충전기를 비운다. */
    @Transactional
    public ChargeSession close(Long sessionId, OffsetDateTime at,
                               String reason) {
        ChargeSession session = find(sessionId);
        if (session.status() == SessionStatus.CLOSED) {
            return session;
        }
        session.close(at, reason);
        log.info("충전 세션 종료 {} 사유 {}", session.code(), reason);
        return session;
    }

    /** 폴링이 받아 온 적산값을 기록한다. */
    @Transactional
    public void recordMeter(Long sessionId, OffsetDateTime at, int energyWh,
                            BigDecimal currentA, Short soc) {
        ChargeSession session = find(sessionId);
        session.updateMeter(energyWh, soc);
        meters.save(new SessionMeter(session, at, energyWh, currentA, soc));
    }

    /**
     * 종료 보고를 못 받은 세션의 종료 시각을 역산한다.
     *
     * <p>충전기가 FINISHING 을 빠뜨린 채 CHARGING 만 계속 올려 보내는
     * 고장이 있다. 그때는 적산 샘플에서 전류가 마지막으로 흐른 시각을
     * 찾아 종료 시각으로 삼는다. 추정이므로 사유에 남겨 두고, 사람이
     * 볼 수 있게 한다.</p>
     */
    @Transactional
    public Optional<OffsetDateTime> inferEndedAt(Long sessionId) {
        ChargeSession session = find(sessionId);
        if (session.endedAt() != null) {
            return Optional.of(session.endedAt());
        }
        Optional<OffsetDateTime> last =
                meters.findLastEnergizedAt(sessionId);
        last.ifPresent(at -> {
            session.finish(at, session.energyWh(), session.socPercent());
            log.warn("종료 보고 누락 — 적산 기록으로 {} 를 종료 시각으로 추정",
                    at);
        });
        return last;
    }

    /** 충전기 응답이 끊긴 구역의 세션을 상태 불명으로 표시한다. */
    @Transactional
    public int markUnknownFor(Charger charger) {
        List<ChargeSession> open = sessions.findOpenByChargerId(charger.id());
        open.forEach(ChargeSession::markUnknown);
        return open.size();
    }

    @Transactional(readOnly = true)
    public ChargeSession find(Long id) {
        return sessions.findById(id).orElseThrow(
                () -> new BusinessException(ChargingErrorCode.SESSION_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public Optional<ChargeSession> activeOn(String chargerCode) {
        return chargers.findByCode(chargerCode)
                .flatMap(c -> sessions.findActiveByChargerId(c.id()));
    }

    /**
     * 세션 코드를 만든다.
     *
     * <p>날짜 + 일련번호 형식이다. UUID 를 쓰지 않은 까닭은 현장 때문이다.
     * 관리자가 전화로 "CS-20260514-0012 건이요" 라고 말할 수 있어야 한다.
     * UUID 를 불러 주려면 서른여섯 글자를 읽어야 한다.</p>
     */
    private String nextCode(OffsetDateTime now) {
        long sequence = sessions.count() + 1;
        return String.format("CS-%s-%04d", CODE_DATE.format(now), sequence);
    }
}
