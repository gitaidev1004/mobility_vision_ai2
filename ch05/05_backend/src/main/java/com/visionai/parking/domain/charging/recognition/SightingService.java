package com.visionai.parking.domain.charging.recognition;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.charging.ev.EvVehicle;
import com.visionai.parking.domain.charging.ev.EvVehicleRepository;
import com.visionai.parking.domain.charging.reservation.ReservationService;
import com.visionai.parking.domain.charging.session.ChargeSession;
import com.visionai.parking.domain.charging.session.ChargeSessionRepository;
import com.visionai.parking.domain.charging.station.Charger;
import com.visionai.parking.domain.charging.station.ChargerRepository;
import com.visionai.parking.domain.charging.support.ChargingErrorCode;
import com.visionai.parking.domain.vehicle.PlateNumbers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * AI 서버가 보낸 관측 결과를 업무로 옮긴다.
 *
 * <p>인식 결과를 그대로 믿지 않는다. 믿지 않는 방법이 두 가지다. 하나는
 * 신뢰도 분기(AUTO/REVIEW/RETAKE)를 그대로 따르는 것이고, 다른 하나는
 * 번호를 업무 서버에서 다시 정규화하는 것이다. 두 번째가 중요한 이유는
 * 번호가 AI 인식 말고 관리자 수기 입력으로도 들어오기 때문이다.</p>
 */
@Service
public class SightingService {

    private static final Logger log =
            LoggerFactory.getLogger(SightingService.class);

    private final VehicleSightingRepository sightings;
    private final ChargerRepository chargers;
    private final EvVehicleRepository vehicles;
    private final ChargeSessionRepository sessions;
    private final ReservationService reservationService;

    public SightingService(VehicleSightingRepository sightings,
                           ChargerRepository chargers,
                           EvVehicleRepository vehicles,
                           ChargeSessionRepository sessions,
                           ReservationService reservationService) {
        this.sightings = sightings;
        this.chargers = chargers;
        this.vehicles = vehicles;
        this.sessions = sessions;
        this.reservationService = reservationService;
    }

    /**
     * 관측 한 건을 기록한다.
     *
     * <p>번호를 못 읽었어도 행을 남긴다. '차는 있는데 번호를 모름' 이라는
     * 사실이 장기 점유 판정의 입력이 되기 때문이다. 번호가 없다고 버리면
     * 그 구역은 관측이 없는 것이 되고, 판정은 UNKNOWN 으로 떨어진다.</p>
     */
    @Transactional
    public VehicleSighting record(String chargerCode, OffsetDateTime seenAt,
                                  String rawText, Double detectConf,
                                  Double ocrConf,
                                  VehicleSighting.CableHint cableHint,
                                  VehicleSighting.SightingDecision decision,
                                  String imagePath) {
        Charger charger = chargers.findByCode(chargerCode).orElseThrow(
                () -> new BusinessException(ChargingErrorCode.CHARGER_NOT_FOUND));

        // AI 가 준 문자열을 업무 서버에서 한 번 더 정규화한다.
        String normalized = PlateNumbers.normalize(rawText);
        String plate = PlateNumbers.isValid(normalized) ? normalized : null;
        EvVehicle vehicle = plate == null ? null
                : vehicles.findByPlateNumber(plate).orElse(null);

        // 명부에 없는 번호는 자동 처리로 올리지 않는다.
        VehicleSighting.SightingDecision finalDecision =
                (plate != null && vehicle == null
                        && decision == VehicleSighting.SightingDecision.AUTO)
                        ? VehicleSighting.SightingDecision.REVIEW
                        : decision;

        VehicleSighting sighting = new VehicleSighting(charger, seenAt, plate,
                rawText, vehicle, toDecimal(detectConf), toDecimal(ocrConf),
                cableHint, finalDecision, imagePath);
        VehicleSighting saved = sightings.save(sighting);

        checkConflict(charger, saved);
        return saved;
    }

    /**
     * 영상 추정과 충전기 보고가 어긋나면 로그를 남긴다.
     *
     * <p>어긋남을 판정에 쓰지는 않는다. 영상 보조 지표의 정확도가 69%
     * 이므로, 어긋남의 3분의 1은 영상 쪽이 틀린 것이다. 다만 같은 구역에서
     * 어긋남이 반복되면 카메라 각도나 충전기 쪽에 진짜 문제가 있다는
     * 신호이므로, 기록해 두고 주기적으로 센다.</p>
     */
    private void checkConflict(Charger charger, VehicleSighting sighting) {
        boolean plugged = charger.state().plugged();
        if (sighting.conflictsWith(plugged)) {
            log.info("케이블 지표 불일치 {} 영상={} 충전기={}", charger.code(),
                    sighting.cableHint(), charger.state());
        }
    }

    /** 인식된 차량을 예약과 대조한다. 5.5 (5)의 본체다. */
    @Transactional(readOnly = true)
    public ReservationService.ArrivalMatch matchReservation(String chargerCode,
                                                            String plateNumber,
                                                            OffsetDateTime now) {
        Charger charger = chargers.findByCode(chargerCode).orElseThrow(
                () -> new BusinessException(ChargingErrorCode.CHARGER_NOT_FOUND));
        return reservationService.matchArrival(charger.id(),
                PlateNumbers.normalize(plateNumber), now);
    }

    /**
     * 관측 결과를 진행 중인 세션에 이어 붙인다.
     *
     * <p>세션이 번호 없이 열렸는데 나중에 번호가 읽히는 일이 흔하다.
     * 입차 순간에는 차가 비스듬히 서 있어 번호판이 안 보이다가, 주차가
     * 끝나면 보인다. 그때 세션에 번호를 채워 넣는다.</p>
     */
    @Transactional(readOnly = true)
    public Optional<ChargeSession> linkToSession(String chargerCode) {
        return chargers.findByCode(chargerCode)
                .flatMap(c -> sessions.findActiveByChargerId(c.id()));
    }

    @Transactional(readOnly = true)
    public List<VehicleSighting> needingReview(OffsetDateTime since) {
        return sightings.findNeedingReview(since);
    }

    @Transactional(readOnly = true)
    public Optional<VehicleSighting> lastSeen(Long chargerId) {
        return sightings.findFirstByChargerIdOrderBySeenAtDesc(chargerId);
    }

    private static BigDecimal toDecimal(Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }
}
