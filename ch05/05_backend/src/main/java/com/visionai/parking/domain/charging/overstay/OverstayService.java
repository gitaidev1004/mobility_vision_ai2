package com.visionai.parking.domain.charging.overstay;

import com.visionai.parking.domain.charging.occupancy.OverstayDecision;
import com.visionai.parking.domain.charging.occupancy.OverstayPolicy;
import com.visionai.parking.domain.charging.occupancy.OverstayRequest;
import com.visionai.parking.domain.charging.occupancy.OverstayVerdict;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.domain.charging.ev.EvVehicle;
import com.visionai.parking.domain.charging.recognition.VehicleSighting;
import com.visionai.parking.domain.charging.recognition.VehicleSightingRepository;
import com.visionai.parking.domain.charging.session.ChargeSession;
import com.visionai.parking.domain.charging.session.ChargeSessionRepository;
import com.visionai.parking.domain.charging.station.Charger;
import com.visionai.parking.domain.charging.station.ChargerRepository;
import com.visionai.parking.domain.charging.support.ChargingErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 장기 점유 판정을 업무에 붙이는 서비스.
 *
 * <p>판정 자체는 {@link OverstayPolicy} 가 한다. 이 서비스가 하는 일은
 * 그 앞뒤다. 앞에서는 서로 다른 세 곳에서 입력을 모으고, 뒤에서는 결과를
 * 이력으로 쌓고 알림을 만든다.</p>
 *
 * <p>입력을 모으는 쪽이 특히 중요하다.</p>
 * <ul>
 *   <li>충전 종료 시각 — {@code charge_session} (충전기 API 에서 왔다)</li>
 *   <li>마지막 관측 시각 — {@code vehicle_sighting} (카메라에서 왔다)</li>
 *   <li>데이터 누락 시간 — {@code charger.lastOkAt} (폴링 기록에서 왔다)</li>
 * </ul>
 *
 * <p>세 출처가 모두 독립이므로 어느 하나가 비어 있을 수 있고, 그 조합이
 * 전부 다른 뜻을 갖는다. 그 해석을 서비스에 흩어 두지 않고 순수 자바
 * 판정기 한곳에 모은 것이 이 설계의 요점이다.</p>
 */
@Service
public class OverstayService {

    private static final Logger log = LoggerFactory.getLogger(OverstayService.class);

    private final OverstayPolicy policy;
    private final ChargeSessionRepository sessions;
    private final ChargerRepository chargers;
    private final VehicleSightingRepository sightings;
    private final OverstayJudgementRepository judgements;
    private final OverstayNotificationRepository notifications;

    public OverstayService(OverstayPolicy policy,
                           ChargeSessionRepository sessions,
                           ChargerRepository chargers,
                           VehicleSightingRepository sightings,
                           OverstayJudgementRepository judgements,
                           OverstayNotificationRepository notifications) {
        this.policy = policy;
        this.sessions = sessions;
        this.chargers = chargers;
        this.sightings = sightings;
        this.judgements = judgements;
        this.notifications = notifications;
    }

    // ---------------------------------------------------------- 일괄 판정
    /**
     * 충전이 끝났는데 아직 커넥터가 꽂혀 있는 세션을 모두 판정한다.
     *
     * <p>스케줄러가 1분마다 부른다. 판정 결과가 직전과 같으면 이력을
     * 쌓지 않는다. 1분마다 같은 GRACE 를 쌓으면 하루에 1,440행이 생기고,
     * 정작 바뀐 순간을 찾기 어려워진다. 이력은 '변화'를 남기는 것이지
     * '시각'을 남기는 것이 아니다.</p>
     */
    @Transactional
    public List<OverstayJudgement> judgeAll(OffsetDateTime now) {
        List<OverstayJudgement> changed = new ArrayList<>();
        for (ChargeSession session : sessions.findFinishedButPlugged()) {
            judgeSession(session, now).ifPresent(changed::add);
        }
        // 세션이 없는데 차가 서 있는 구역도 본다. 예약도 충전도 없이
        // 자리를 차지한 차가 여기서 잡힌다.
        for (Charger charger : chargers.findAll()) {
            if (sessions.findActiveByChargerId(charger.id()).isEmpty()) {
                judgeChargerWithoutSession(charger, now).ifPresent(changed::add);
            }
        }
        if (!changed.isEmpty()) {
            log.info("장기 점유 판정 {}건 변경", changed.size());
        }
        return changed;
    }

    /** 세션 한 건을 판정하고, 직전과 달라졌을 때만 이력을 남긴다. */
    @Transactional
    public Optional<OverstayJudgement> judgeSession(ChargeSession session,
                                                    OffsetDateTime now) {
        Charger charger = session.charger();
        OverstayRequest request = buildRequest(session, charger, now);
        OverstayDecision decision = policy.judge(request);

        Optional<OverstayJudgement> previous =
                judgements.findFirstBySessionIdOrderByJudgedAtDesc(session.id());
        if (unchanged(previous, decision)) {
            return Optional.empty();
        }

        // 상태를 모른다는 사실을 세션에도 반영한다. 화면이 세션만 보고
        // 그리는 경우가 있어, 판정 이력에만 남기면 화면이 거짓말을 한다.
        if (decision.verdict() == OverstayVerdict.UNKNOWN) {
            session.markUnknown();
        }

        OverstayJudgement saved = judgements.save(
                new OverstayJudgement(session, charger, now, request, decision));
        if (decision.notifiable()) {
            notify(saved, session, decision);
        }
        return Optional.of(saved);
    }

    /**
     * 세션 없이 서 있는 차량을 판정한다.
     *
     * <p>충전 종료 시각이 없으므로 판정은 NONE 아니면 UNKNOWN 이다.
     * 과태료를 매기지는 않지만 관리자 확인 목록에는 올라가야 한다.
     * 충전할 생각이 없는 차가 충전 구역을 쓰는 것도 장기 점유이기
     * 때문이다. 다만 그 판단에는 영상만으로 부족해, 이 경로는 사람에게
     * 넘기고 끝낸다.</p>
     */
    @Transactional
    public Optional<OverstayJudgement> judgeChargerWithoutSession(
            Charger charger, OffsetDateTime now) {
        Optional<VehicleSighting> seen =
                sightings.findFirstByChargerIdOrderBySeenAtDesc(charger.id());
        if (seen.isEmpty()) {
            return Optional.empty();
        }
        OverstayRequest request = new OverstayRequest(
                charger.kind(), null, seen.get().seenAt(), now,
                (int) Math.min(Integer.MAX_VALUE, charger.dataGapSeconds(now)),
                false, false);
        OverstayDecision decision = policy.judge(request);
        if (decision.verdict() == OverstayVerdict.NONE) {
            return Optional.empty();
        }
        Optional<OverstayJudgement> previous =
                judgements.findFirstByChargerIdOrderByJudgedAtDesc(charger.id());
        if (unchanged(previous, decision)) {
            return Optional.empty();
        }
        return Optional.of(judgements.save(
                new OverstayJudgement(null, charger, now, request, decision)));
    }

    // ---------------------------------------------------------- 입력 수집
    /**
     * 세 출처에서 판정 입력을 모은다.
     *
     * <p>이 메서드 한 곳만 보면 판정의 모든 입력이 어디서 왔는지 알 수
     * 있다. 입력을 모으는 코드가 흩어지면, 나중에 "이 값이 왜 null 이지"
     * 를 추적하느라 하루를 쓴다.</p>
     */
    OverstayRequest buildRequest(ChargeSession session, Charger charger,
                                 OffsetDateTime now) {
        OffsetDateTime lastSeen = sightings
                .findFirstByChargerIdOrderBySeenAtDesc(charger.id())
                .map(VehicleSighting::seenAt)
                .orElse(null);
        long gap = charger.dataGapSeconds(now);
        EvVehicle vehicle = session.vehicle();
        return new OverstayRequest(
                charger.kind(),
                session.endedAt(),
                lastSeen,
                now,
                (int) Math.min(Integer.MAX_VALUE, gap),
                false,
                vehicle != null && vehicle.discountable());
    }

    /** 판정값과 초과 분이 모두 같으면 바뀌지 않은 것으로 본다. */
    private boolean unchanged(Optional<OverstayJudgement> previous,
                              OverstayDecision decision) {
        return previous.filter(p -> p.verdict() == decision.verdict()
                        && p.overMinutes() == decision.overMinutes())
                .isPresent();
    }

    // ---------------------------------------------------------- 알림
    /**
     * 알림을 만든다. 같은 단계는 한 번만 나간다.
     *
     * <p>유일 제약에 걸릴 것을 알면서도 먼저 조회로 확인한다. 제약 위반
     * 예외를 받아 넘기는 방식은 트랜잭션을 더럽히기 때문이다. 예외가
     * 나면 그 트랜잭션은 이미 롤백 표시가 붙어, 뒤에 이어지는 판정 저장도
     * 함께 날아간다.</p>
     */
    private void notify(OverstayJudgement judgement, ChargeSession session,
                        OverstayDecision decision) {
        OverstayNotification.Stage stage =
                OverstayNotification.Stage.forOverMinutes(decision.overMinutes());
        if (notifications.existsBySessionIdAndStage(session.id(), stage)) {
            return;
        }
        EvVehicle vehicle = session.vehicle();
        String target = vehicle != null && vehicle.ownerPhone() != null
                ? vehicle.ownerPhone() : "관리자";
        OverstayNotification.Channel channel = vehicle != null
                ? OverstayNotification.Channel.SMS
                : OverstayNotification.Channel.DASHBOARD;
        notifications.save(new OverstayNotification(judgement, session, stage,
                channel, target, judgement.judgedAt()));
        log.info("장기 점유 알림 {} {} {} (초과 {}분)", stage, channel, target,
                decision.overMinutes());
    }

    // ---------------------------------------------------------- 관리자 확인
    /**
     * 관리자가 후보를 확정한다.
     *
     * <p>확정은 사람만 할 수 있다. 자동으로 CONFIRMED 까지 올리지 않는
     * 이유는, 과태료가 실제로 부과되는 단계이기 때문이다. 영상과 충전기
     * 데이터가 아무리 또렷해도 현장에서만 알 수 있는 사정이 있다.
     * 고장으로 커넥터가 안 빠지는 경우가 한 예다.</p>
     */
    @Transactional
    public OverstayJudgement confirm(Long sessionId, OffsetDateTime now,
                                     String admin) {
        ChargeSession session = sessions.findById(sessionId).orElseThrow(
                () -> new BusinessException(ChargingErrorCode.SESSION_NOT_FOUND));
        OverstayJudgement latest = judgements
                .findFirstBySessionIdOrderByJudgedAtDesc(sessionId)
                .orElseThrow(() -> new BusinessException(
                        ChargingErrorCode.OVERSTAY_NOT_CONFIRMABLE));
        if (latest.verdict() != OverstayVerdict.CANDIDATE) {
            throw new BusinessException(
                    ChargingErrorCode.OVERSTAY_NOT_CONFIRMABLE,
                    "현재 판정이 " + latest.verdict().label() + " 입니다.");
        }

        OverstayRequest request =
                buildRequest(session, session.charger(), now).confirmed();
        OverstayDecision decision = policy.judge(request);
        OverstayJudgement saved = judgements.save(new OverstayJudgement(
                session, session.charger(), now, request, decision));

        notifications.findBySessionIdAndStage(sessionId,
                        OverstayNotification.Stage.forOverMinutes(
                                decision.overMinutes()))
                .ifPresent(n -> n.acknowledge(now, admin));
        log.info("장기 점유 확정 세션 {} 금액 {}원 확인자 {}", sessionId,
                decision.feeAmount(), admin);
        return saved;
    }

    // ---------------------------------------------------------- 조회
    @Transactional(readOnly = true)
    public List<OverstayJudgement> latestPerCharger() {
        return judgements.findLatestPerCharger();
    }

    @Transactional(readOnly = true)
    public List<OverstayJudgement> candidates(OffsetDateTime since) {
        return judgements.findRecentByVerdicts(
                List.of(OverstayVerdict.CANDIDATE, OverstayVerdict.CONFIRMED),
                since);
    }

    /** 확인이 필요한 목록. UNKNOWN 은 후보가 아니라 여기로 간다. */
    @Transactional(readOnly = true)
    public List<OverstayJudgement> needingReview(OffsetDateTime since) {
        return judgements.findRecentByVerdicts(List.of(OverstayVerdict.UNKNOWN),
                since);
    }
}
