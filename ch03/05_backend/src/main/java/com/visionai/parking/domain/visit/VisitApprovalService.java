package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.visit.dto.VisitResponse;
import com.visionai.parking.security.AppUserDetails;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리사무소의 승인·반려 처리.
 *
 * <p>승인과 반려를 예약 서비스에 함께 두지 않고 떼어 냈다. 두 기능은
 * 부르는 사람도, 권한도, 감사 로그의 성격도 다르다. 한 클래스에 묶으면
 * {@code @PreAuthorize} 가 메서드마다 달라져 읽기 어려워진다.</p>
 */
@Service
public class VisitApprovalService {

    private final VisitReservationRepository repository;
    private final VisitAccessPolicy accessPolicy;
    private final VisitAuditService auditService;

    public VisitApprovalService(VisitReservationRepository repository,
                                VisitAccessPolicy accessPolicy,
                                VisitAuditService auditService) {
        this.repository = repository;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
    }

    /** 승인 대기 목록. 오래 기다린 건을 먼저 보여 준다. */
    @Transactional(readOnly = true)
    public List<VisitResponse> pending(AppUserDetails staff) {
        accessPolicy.checkApprove(staff);
        return repository.findByStatusOrderByVisitFromAsc(VisitStatus.REQUESTED)
                .stream().map(VisitResponse::from).toList();
    }

    @Transactional
    public VisitResponse approve(AppUserDetails staff, Long visitId) {
        accessPolicy.checkApprove(staff);
        VisitReservation reservation = find(visitId);
        String before = reservation.getStatus().name();
        reservation.approve(staff.userId(), OffsetDateTime.now());
        VisitReservation saved = persist(reservation);
        auditService.record(AuditAction.APPROVE, "VISIT", visitId, staff,
                before, saved.getStatus().name(), null);
        return VisitResponse.from(saved);
    }

    @Transactional
    public VisitResponse reject(AppUserDetails staff, Long visitId, String reason) {
        accessPolicy.checkApprove(staff);
        VisitReservation reservation = find(visitId);
        String before = reservation.getStatus().name();
        reservation.reject(staff.userId(), OffsetDateTime.now(), reason);
        VisitReservation saved = persist(reservation);
        auditService.record(AuditAction.REJECT, "VISIT", visitId, staff,
                before, saved.getStatus().name(), reason);
        return VisitResponse.from(saved);
    }

    private VisitReservation find(Long visitId) {
        return repository.findById(visitId)
                .orElseThrow(() -> new BusinessException(ErrorCode.VISIT_NOT_FOUND));
    }

    /**
     * 저장하면서 동시 처리 충돌을 업무 예외로 바꾼다.
     *
     * <p>담당자 둘이 같은 건을 동시에 열어 한 명은 승인, 한 명은 반려를
     * 누르면 버전이 어긋나 뒤에 저장한 쪽이 실패한다. 그 실패를 그대로
     * 500 으로 흘리면 담당자는 자기가 처리한 줄 안다.</p>
     */
    private VisitReservation persist(VisitReservation reservation) {
        try {
            return repository.saveAndFlush(reservation);
        } catch (ObjectOptimisticLockingFailureException ex) {
            throw new BusinessException(ErrorCode.VISIT_STATUS_CONFLICT,
                    "다른 담당자가 먼저 처리했습니다. 목록을 새로 고쳐 주세요.", ex);
        }
    }
}
