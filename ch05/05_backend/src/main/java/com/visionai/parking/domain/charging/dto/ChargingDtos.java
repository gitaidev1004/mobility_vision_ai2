package com.visionai.parking.domain.charging.dto;

import com.visionai.parking.domain.charging.overstay.OverstayJudgement;
import com.visionai.parking.domain.charging.recognition.VehicleSighting;
import com.visionai.parking.domain.charging.reservation.Reservation;
import com.visionai.parking.domain.charging.session.ChargeSession;
import com.visionai.parking.domain.charging.station.Charger;
import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;

/**
 * 충전 업무 API 의 요청·응답 자료형 모음.
 *
 * <p>엔티티를 그대로 응답에 쓰지 않는다. 지연 로딩 때문에 직렬화 중에
 * 질의가 터지기도 하고, 소유자 전화번호처럼 화면에 따라 가려야 하는
 * 값이 섞여 있기 때문이다. 변환 비용이 아깝지만 그보다 사고가 비싸다.</p>
 */
public final class ChargingDtos {

    private ChargingDtos() {
    }

    // ------------------------------------------------------------ 요청
    public record ReservationCreateRequest(
            @NotBlank String chargerCode,
            @NotBlank String plateNumber,
            @NotNull OffsetDateTime reservedFrom,
            @NotNull OffsetDateTime reservedTo
    ) {
    }

    public record SessionOpenRequest(
            @NotBlank String chargerCode,
            String plateNumber
    ) {
    }

    public record SightingRequest(
            @NotBlank String chargerCode,
            @NotNull OffsetDateTime seenAt,
            String rawText,
            @DecimalMin("0.0") @DecimalMax("1.0") Double detectConf,
            @DecimalMin("0.0") @DecimalMax("1.0") Double ocrConf,
            VehicleSighting.CableHint cableHint,
            VehicleSighting.SightingDecision decision,
            String imagePath
    ) {
    }

    public record ConfirmRequest(@NotBlank String adminId) {
    }

    // ------------------------------------------------------------ 응답
    /** 대시보드 한 칸. 충전기 상태와 그 위의 판정을 한꺼번에 담는다. */
    public record ChargerCardResponse(
            String chargerCode,
            String bayCode,
            String kind,
            String state,
            String stateLabel,
            String plateNumber,
            Integer dwellMinutes,
            Integer energyWh,
            Long dataGapSeconds,
            String verdict,
            String verdictLabel
    ) {
        public static ChargerCardResponse of(Charger charger,
                                             ChargeSession session,
                                             OverstayJudgement judgement,
                                             OffsetDateTime now) {
            Long dwell = session == null ? null : session.dwellMinutes(now);
            return new ChargerCardResponse(
                    charger.code(),
                    charger.bayCode(),
                    charger.kind().label(),
                    charger.state().name(),
                    charger.state().label(),
                    session == null ? null : session.plateNumber(),
                    dwell == null ? null : dwell.intValue(),
                    session == null ? null : session.energyWh(),
                    charger.dataGapSeconds(now),
                    judgement == null ? null : judgement.verdict().name(),
                    judgement == null ? null : judgement.verdict().label());
        }
    }

    public record ReservationResponse(
            Long reservationId,
            String chargerCode,
            String plateNumber,
            String ownerName,
            OffsetDateTime reservedFrom,
            OffsetDateTime reservedTo,
            String status,
            String statusLabel,
            OffsetDateTime arrivedAt
    ) {
        public static ReservationResponse of(Reservation r) {
            return new ReservationResponse(
                    r.id(), r.charger().code(), r.vehicle().plateNumber(),
                    r.vehicle().ownerName(), r.reservedFrom(), r.reservedTo(),
                    r.status().name(), r.status().label(), r.arrivedAt());
        }
    }

    public record SessionResponse(
            Long sessionId,
            String sessionCode,
            String chargerCode,
            String plateNumber,
            String status,
            String statusLabel,
            OffsetDateTime startedAt,
            OffsetDateTime endedAt,
            OffsetDateTime unpluggedAt,
            Long chargingMinutes,
            Long dwellMinutes,
            int energyWh,
            Short socPercent
    ) {
        public static SessionResponse of(ChargeSession s, OffsetDateTime now) {
            return new SessionResponse(
                    s.id(), s.code(), s.charger().code(), s.plateNumber(),
                    s.status().name(), s.status().label(),
                    s.startedAt(), s.endedAt(), s.unpluggedAt(),
                    s.chargingMinutes(), s.dwellMinutes(now),
                    s.energyWh(), s.socPercent());
        }
    }

    /** 장기 점유 후보 한 줄. 화면이 쓰는 값만 담는다. */
    public record OverstayResponse(
            Long judgementId,
            Long sessionId,
            String chargerCode,
            String plateNumber,
            String ownerName,
            String verdict,
            String verdictLabel,
            OffsetDateTime chargeEndedAt,
            OffsetDateTime lastSeenAt,
            int dwellMinutes,
            int graceMinutes,
            int overMinutes,
            int dataGapSec,
            int feeAmount,
            String reason
    ) {
        public static OverstayResponse of(OverstayJudgement j) {
            ChargeSession session = j.session();
            return new OverstayResponse(
                    j.id(),
                    session == null ? null : session.id(),
                    j.charger().code(),
                    session == null ? null : session.plateNumber(),
                    session == null || session.vehicle() == null ? null
                            : session.vehicle().ownerName(),
                    j.verdict().name(), j.verdict().label(),
                    j.chargeEndedAt(), j.lastSeenAt(),
                    j.dwellMinutes(), j.graceMinutes(), j.overMinutes(),
                    j.dataGapSec(), j.feeAmount(), j.reason());
        }
    }

    public record SightingResponse(
            Long sightingId,
            String chargerCode,
            OffsetDateTime seenAt,
            String plateNumber,
            String rawText,
            String cableHint,
            String decision,
            boolean registered
    ) {
        public static SightingResponse of(VehicleSighting v) {
            return new SightingResponse(v.id(), v.charger().code(), v.seenAt(),
                    v.plateNumber(), v.rawText(), v.cableHint().name(),
                    v.decision().name(), v.vehicle() != null);
        }
    }

    /** 통계 한 줄. */
    public record VerdictStatResponse(String verdict, String label, long count,
                                      long feeTotal) {
    }

    public record UtilizationResponse(String chargerCode, String kind,
                                      double chargingRate, double idleRate,
                                      long idleMinutes) {
    }
}
