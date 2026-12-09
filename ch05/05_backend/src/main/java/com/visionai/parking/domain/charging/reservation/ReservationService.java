package com.visionai.parking.domain.charging.reservation;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.charging.ev.EvVehicle;
import com.visionai.parking.domain.charging.ev.EvVehicleRepository;
import com.visionai.parking.domain.charging.station.Charger;
import com.visionai.parking.domain.charging.station.ChargerRepository;
import com.visionai.parking.domain.charging.station.ChargerState;
import com.visionai.parking.domain.charging.support.ChargingErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 충전 예약 업무.
 *
 * <p>겹침을 두 번 막는다. 먼저 조회로 걸러 사용자에게 친절한 메시지를
 * 주고, 그래도 빠져나간 것은 DB 의 배타 제약이 잡는다. 두 번 막는 것이
 * 중복이 아닌 이유는 막는 시점이 다르기 때문이다. 조회는 요청을 받은
 * 순간을, 제약은 저장하는 순간을 본다. 그 사이에 다른 트랜잭션이
 * 끼어들 수 있다.</p>
 */
@Service
public class ReservationService {

    private static final Logger log =
            LoggerFactory.getLogger(ReservationService.class);

    private final ReservationRepository reservations;
    private final ChargerRepository chargers;
    private final EvVehicleRepository vehicles;

    public ReservationService(ReservationRepository reservations,
                              ChargerRepository chargers,
                              EvVehicleRepository vehicles) {
        this.reservations = reservations;
        this.chargers = chargers;
        this.vehicles = vehicles;
    }

    /**
     * 예약을 만든다.
     *
     * <p>{@code DataIntegrityViolationException} 을 잡아 업무 예외로 바꾼다.
     * 그대로 올리면 500 이 나가고, 사용자는 "서버 오류"만 본다. 사실은
     * 사용자가 고칠 수 있는 문제이므로 409 와 함께 이유를 알려야 한다.</p>
     */
    @Transactional
    public Reservation create(String chargerCode, String plateNumber,
                              OffsetDateTime from, OffsetDateTime to,
                              OffsetDateTime now) {
        Charger charger = chargers.findByCode(chargerCode).orElseThrow(
                () -> new BusinessException(ChargingErrorCode.CHARGER_NOT_FOUND));
        EvVehicle vehicle = vehicles.findByPlateNumber(plateNumber).orElseThrow(
                () -> new BusinessException(ChargingErrorCode.VEHICLE_NOT_FOUND));

        // 고장난 충전기에는 예약을 받지 않는다. 받아 두면 그 시간대가
        // 묶인 채로 수리가 늦어지고, 다른 차도 못 쓴다.
        if (charger.state() == ChargerState.FAULTED) {
            throw new BusinessException(ChargingErrorCode.CHARGER_NOT_AVAILABLE,
                    charger.code() + " 는 점검 중입니다.");
        }

        List<Reservation> overlapping =
                reservations.findOverlapping(charger.id(), from, to);
        if (!overlapping.isEmpty()) {
            Reservation first = overlapping.get(0);
            throw new BusinessException(ChargingErrorCode.RESERVATION_OVERLAP,
                    String.format("%s 에 %s~%s 예약이 이미 있습니다.",
                            charger.code(), first.reservedFrom(),
                            first.reservedTo()));
        }

        Reservation reservation =
                new Reservation(charger, vehicle, from, to, now);
        try {
            return reservations.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException exc) {
            // 조회와 저장 사이에 다른 요청이 먼저 들어온 경우.
            log.warn("예약 배타 제약 위반: {} {}~{}", chargerCode, from, to);
            throw new BusinessException(ChargingErrorCode.RESERVATION_OVERLAP,
                    "방금 다른 예약이 먼저 등록되었습니다. 시간을 다시 선택해 주세요.");
        }
    }

    @Transactional
    public Reservation cancel(Long reservationId, OffsetDateTime now,
                              String reason) {
        Reservation reservation = find(reservationId);
        reservation.cancel(now, reason);
        return reservation;
    }

    @Transactional
    public Reservation confirm(Long reservationId) {
        Reservation reservation = find(reservationId);
        reservation.confirm();
        return reservation;
    }

    /**
     * 인식된 차량을 예약과 맞춰 본다.
     *
     * <p>도착 창이 열린 예약 중에서 번호가 같은 것을 먼저 찾는다. 없으면
     * 가장 이른 예약을 돌려주되 '불일치'로 표시한다. 여기서 예약을
     * 자동으로 ARRIVED 로 바꾸지 않는 것이 중요하다. 번호 인식이 한 글자
     * 틀렸을 수 있고, 그러면 남의 예약이 소진된다.</p>
     */
    @Transactional(readOnly = true)
    public ArrivalMatch matchArrival(Long chargerId, String plateNumber,
                                     OffsetDateTime now) {
        OffsetDateTime windowStart = now.plus(Reservation.ARRIVAL_WINDOW);
        List<Reservation> open =
                reservations.findArrivable(chargerId, windowStart, now);
        if (open.isEmpty()) {
            return new ArrivalMatch(null, MatchState.NO_RESERVATION);
        }
        for (Reservation reservation : open) {
            if (reservation.vehicle().plateNumber().equals(plateNumber)) {
                return new ArrivalMatch(reservation, MatchState.MATCHED);
            }
        }
        return new ArrivalMatch(open.get(0), MatchState.PLATE_MISMATCH);
    }

    @Transactional
    public Reservation markArrived(Long reservationId, OffsetDateTime now) {
        Reservation reservation = find(reservationId);
        reservation.markArrived(now);
        return reservation;
    }

    /** 시간이 지나도록 오지 않은 예약을 정리한다. 배치가 10분마다 부른다. */
    @Transactional
    public int closeExpired(OffsetDateTime now) {
        List<Reservation> expired = reservations.findExpired(now);
        expired.forEach(r -> r.markNoShow(now));
        if (!expired.isEmpty()) {
            log.info("미도착 예약 {}건 정리", expired.size());
        }
        return expired.size();
    }

    @Transactional(readOnly = true)
    public List<Reservation> byCharger(Long chargerId) {
        return reservations.findByChargerIdOrderByReservedFromDesc(chargerId);
    }

    private Reservation find(Long id) {
        return reservations.findById(id).orElseThrow(
                () -> new BusinessException(
                        ChargingErrorCode.RESERVATION_NOT_FOUND));
    }

    /** 예약 대조 결과. */
    public record ArrivalMatch(Reservation reservation, MatchState state) {
        public boolean matched() {
            return state == MatchState.MATCHED;
        }
    }

    public enum MatchState {
        MATCHED("예약 일치"),
        PLATE_MISMATCH("예약 차량과 다름"),
        NO_RESERVATION("예약 없음");

        private final String label;

        MatchState(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
