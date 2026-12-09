package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import com.visionai.parking.ai.AiClient;
import com.visionai.parking.ai.AiVerifyResponse;
import com.visionai.parking.domain.resident.ResidentVehicleRepository;
import com.visionai.parking.domain.visit.dto.EntryResult;
import com.visionai.parking.domain.visit.policy.VisitWindowPolicy;
import com.visionai.parking.domain.visit.policy.WindowDecision;
import com.visionai.parking.domain.visit.policy.WindowVerdict;
import com.visionai.parking.security.AppUserDetails;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 출입구에서 찍힌 사진 한 장을 받아 입차를 판정한다.
 *
 * <p>이 클래스가 3장의 모든 조각을 모은다. AI 서버가 번호를 읽고,
 * 등록·예약 목록과 대조하고, 허용 시간을 따지고, 어긋나면 알림을 남긴다.
 * 네 가지 중 어느 것 하나라도 어긋나면 차단기를 자동으로 열지 않는다.</p>
 *
 * <p>중요한 점은 AI 서버에 DB 를 보여 주지 않는다는 것이다. 대조에 필요한
 * 번호 목록을 여기서 만들어 요청에 실어 보낸다. 목록은 '지금 유효한 등록
 * 차량'과 '지금 시각 앞뒤 유예 안의 예약 차량'으로 좁힌다. 단지 전체 차량을
 * 매번 보내면 요청이 커지고, 유출 사고의 피해 범위도 커진다.</p>
 */
@Service
public class VisitEntryService {

    private final AiClient aiClient;
    private final ResidentVehicleRepository vehicleRepository;
    private final VisitReservationRepository reservationRepository;
    private final VisitWindowPolicy windowPolicy;
    private final VisitAlertService alertService;
    private final VisitAuditService auditService;

    public VisitEntryService(AiClient aiClient,
                             ResidentVehicleRepository vehicleRepository,
                             VisitReservationRepository reservationRepository,
                             VisitWindowPolicy windowPolicy,
                             VisitAlertService alertService,
                             VisitAuditService auditService) {
        this.aiClient = aiClient;
        this.vehicleRepository = vehicleRepository;
        this.reservationRepository = reservationRepository;
        this.windowPolicy = windowPolicy;
        this.alertService = alertService;
        this.auditService = auditService;
    }

    /** 사진 한 장으로 입차를 판정한다. */
    @Transactional
    public EntryResult verify(AppUserDetails staff, String gateCode, byte[] image) {
        OffsetDateTime now = OffsetDateTime.now();
        int grace = windowPolicy.rules().graceMinutes();

        List<String> registered = vehicleRepository.findActivePlateNumbers();
        List<VisitReservation> reservations = reservationRepository.findActiveAround(
                now.minusMinutes(grace), now.plusMinutes(grace));
        List<String> reservedPlates = reservations.stream()
                .map(VisitReservation::getPlateNumber).distinct().toList();

        AiVerifyResponse ai = aiClient.verify(gateCode, image, registered, reservedPlates);
        return decide(staff, gateCode, now, ai, reservations);
    }

    /**
     * 관리자가 번호를 손으로 고쳤을 때 다시 판정한다.
     *
     * <p>사진을 다시 올리지 않는다. 사람이 눈으로 읽어 확정한 번호는
     * AI 가 다시 읽을 이유가 없고, 다시 읽으면 오히려 사람이 고친 값이
     * 덮어써진다.</p>
     */
    @Transactional
    public EntryResult confirmManually(AppUserDetails staff, String gateCode,
                                       String plateNumber, Long alertId) {
        OffsetDateTime now = OffsetDateTime.now();
        int grace = windowPolicy.rules().graceMinutes();
        List<VisitReservation> reservations = reservationRepository.findActiveAround(
                now.minusMinutes(grace), now.plusMinutes(grace));

        AiVerifyResponse ai = aiClient.rematch(gateCode, plateNumber,
                vehicleRepository.findActivePlateNumbers(),
                reservations.stream().map(VisitReservation::getPlateNumber)
                        .distinct().toList());

        EntryResult result = decide(staff, gateCode, now, ai, reservations);
        if (alertId != null) {
            alertService.resolve(staff, alertId, "수동 확정: " + plateNumber);
        }
        auditService.record(AuditAction.MANUAL_PLATE, "ALERT", alertId, staff,
                ai.plateNumber(), plateNumber, "관리자 수동 확정");
        return result;
    }

    // ------------------------------------------------------------ 판정

    private EntryResult decide(AppUserDetails staff, String gateCode,
                               OffsetDateTime now, AiVerifyResponse ai,
                               List<VisitReservation> reservations) {
        switch (ai.visitClass()) {
            case "REGISTERED":
                // 입주민 차량은 허용 시간을 따지지 않는다. 자기 집에 들어가는
                // 차에 방문 시간을 적용하면 밤늦게 귀가한 입주민이 막힌다.
                return EntryResult.pass(ai, "입주민 등록 차량", null,
                        WindowVerdict.ON_TIME);

            case "RESERVED":
                return judgeReserved(staff, gateCode, now, ai, reservations);

            case "SIMILAR":
                alertService.raise(AlertType.SIMILAR_PLATE, gateCode, ai, null,
                        "한 글자 차이 후보가 있습니다. 번호를 확인해 주세요.");
                return EntryResult.hold(ai, "유사 번호 확인 필요");

            case "UNREADABLE":
                alertService.raise(AlertType.LOW_CONFIDENCE, gateCode, ai, null,
                        "번호를 읽지 못했습니다. 사진을 확인해 주세요.");
                return EntryResult.hold(ai, "인식 신뢰도 부족");

            default:
                alertService.raise(AlertType.UNREGISTERED, gateCode, ai, null,
                        "등록되지 않은 차량이 진입했습니다.");
                return EntryResult.hold(ai, "미등록 차량");
        }
    }

    private EntryResult judgeReserved(AppUserDetails staff, String gateCode,
                                      OffsetDateTime now, AiVerifyResponse ai,
                                      List<VisitReservation> reservations) {
        Optional<VisitReservation> found = reservations.stream()
                .filter(item -> item.getPlateNumber().equals(ai.plateNumber()))
                // 같은 번호로 연달아 예약이 걸려 있으면 시작 시각이 가까운
                // 쪽을 고른다. 오늘 오후 예약과 내일 예약이 함께 잡혔을 때
                // 엉뚱한 건에 입차가 붙는 일을 막는다.
                .min((a, b) -> Long.compare(
                        Math.abs(VisitWindowPolicy.minutesBetween(a.getVisitFrom(), now)),
                        Math.abs(VisitWindowPolicy.minutesBetween(b.getVisitFrom(), now))));

        if (found.isEmpty()) {
            alertService.raise(AlertType.UNREGISTERED, gateCode, ai, null,
                    "예약으로 판정됐으나 해당 예약을 찾지 못했습니다.");
            return EntryResult.hold(ai, "예약을 찾지 못함");
        }

        VisitReservation reservation = found.get();
        WindowDecision decision = windowPolicy.judgeEntry(
                reservation.getVisitFrom(), reservation.getVisitTo(), now);

        if (!decision.passable()) {
            alertService.raise(AlertType.OUT_OF_WINDOW, gateCode, ai,
                    reservation.getId(), decision.reason());
            return EntryResult.hold(ai, decision.reason(), reservation.getId(),
                    decision.verdict());
        }

        reservation.markEntered(now, decision.verdict());
        reservationRepository.save(reservation);
        auditService.record(AuditAction.ENTRY, "VISIT", reservation.getId(), staff,
                null, decision.verdict().name(), decision.reason());
        return EntryResult.pass(ai, decision.reason(), reservation.getId(),
                decision.verdict());
    }
}
