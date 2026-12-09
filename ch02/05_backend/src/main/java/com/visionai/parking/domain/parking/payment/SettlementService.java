package com.visionai.parking.domain.parking.payment;

import java.time.OffsetDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.parking.payment.dto.SettleRequest;
import com.visionai.parking.domain.parking.payment.dto.UnpaidResponse;
import com.visionai.parking.domain.parking.session.ParkingSession;
import com.visionai.parking.domain.parking.session.ParkingSessionRepository;
import com.visionai.parking.domain.parking.session.PaymentStatus;
import com.visionai.parking.domain.user.AppUserRepository;

/**
 * 미정산 내역 조회와 수동 정산을 담당한다.
 *
 * <p>무인 정산기가 있어도 미정산은 반드시 생긴다. 차단기가 고장 나 차를 그냥
 * 내보낸 경우, 카드가 계속 거절된 경우, 입차 기록이 없어 금액을 확정하지
 * 못한 경우가 모두 여기로 모인다. 이 화면이 없으면 그 건들은 영원히 미정산
 * 상태로 남아 매출 집계를 틀어지게 한다.</p>
 */
@Service
@Transactional(readOnly = true)
public class SettlementService {

    private static final Logger log =
            LoggerFactory.getLogger(SettlementService.class);

    private final ParkingSessionRepository sessionRepository;
    private final PaymentRepository paymentRepository;
    private final AppUserRepository userRepository;

    public SettlementService(ParkingSessionRepository sessionRepository,
                             PaymentRepository paymentRepository,
                             AppUserRepository userRepository) {
        this.sessionRepository = sessionRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
    }

    /** 미정산 목록. */
    public List<UnpaidResponse> unpaidList(Long lotId) {
        return sessionRepository.findUnpaid(lotId).stream()
                .map(UnpaidResponse::from).toList();
    }

    public long unpaidCount(Long lotId) {
        return sessionRepository.countUnpaid(lotId);
    }

    /**
     * 수동 정산. 요원이 금액을 받아 정산 완료로 바꾼다.
     *
     * <p>요청에 담긴 금액을 그대로 믿지 않고 세션의 청구 금액과 맞춰 본다.
     * 화면이 오래 열려 있는 동안 관리자가 요금 정책을 바꿔 금액이 달라졌을
     * 수 있다. 다른 금액을 그대로 받으면 장부가 맞지 않는다.</p>
     */
    @Transactional
    public UnpaidResponse settle(SettleRequest request) {
        ParkingSession session = sessionRepository.findById(request.sessionId())
                .orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND,
                        "주차 건을 찾을 수 없습니다. id=" + request.sessionId()));

        if (session.getPaymentStatus() == PaymentStatus.PAID
                || session.getPaymentStatus() == PaymentStatus.EXEMPTED) {
            throw new BusinessException(ErrorCode.ALREADY_SETTLED,
                    "이미 정산이 완료된 주차 건입니다. id=" + session.getId());
        }
        if (request.amount() != session.getFinalAmount()) {
            throw new BusinessException(ErrorCode.PAYMENT_AMOUNT_MISMATCH,
                    String.format("청구 금액은 %,d원입니다(요청 %,d원).",
                            session.getFinalAmount(), request.amount()));
        }

        Payment payment = Payment.paid(session, request.amount(),
                request.method(), request.approvalNo(),
                request.operatorLoginId() == null ? null
                        : userRepository.findByLoginId(request.operatorLoginId())
                        .orElse(null),
                request.memo());

        session.markPaid();
        try {
            paymentRepository.save(payment);
            paymentRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            // 두 창구에서 같은 건을 동시에 정산한 경우다. 성공 결제가 한 건만
            // 남도록 DB 가 막아 준다.
            throw new BusinessException(ErrorCode.ALREADY_SETTLED,
                    "다른 창구에서 이미 정산되었습니다. id=" + session.getId(), ex);
        }

        log.info("수동 정산: session={} 금액={} 수단={}", session.getId(),
                request.amount(), request.method());
        return UnpaidResponse.from(session);
    }

    /** 결제 실패를 기록한다. 세션 상태는 미정산 그대로 둔다. */
    @Transactional
    public void recordFailure(Long sessionId, PaymentMethod method, String reason) {
        ParkingSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SESSION_NOT_FOUND,
                        "주차 건을 찾을 수 없습니다. id=" + sessionId));
        paymentRepository.save(Payment.failed(session,
                session.getFinalAmount(), method, reason));
    }

    /** 수단별 매출 집계. 일일 마감 화면이 쓴다. */
    public List<Object[]> dailySummary(OffsetDateTime from, OffsetDateTime to) {
        return paymentRepository.summarizeByMethod(from, to);
    }
}
