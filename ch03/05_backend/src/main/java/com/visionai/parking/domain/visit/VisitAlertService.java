package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

import com.visionai.parking.ai.AiVerifyResponse;
import com.visionai.parking.common.BusinessException;
import com.visionai.parking.common.ErrorCode;
import com.visionai.parking.domain.visit.dto.AlertResponse;
import com.visionai.parking.security.AppUserDetails;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 미등록·시간 초과·저신뢰도 알림을 만들고 처리한다.
 *
 * <p>같은 차가 몇 초 간격으로 두세 번 찍히는 일이 잦다. 차단기 앞에서
 * 앞뒤로 움직이면 카메라가 그때마다 찍는다. 알림을 그대로 쌓으면 한 대로
 * 알림이 다섯 건 생기고, 관리자는 같은 내용을 다섯 번 닫아야 한다.
 * 그래서 같은 출입구·같은 번호·같은 종류의 미처리 알림이 최근에 있으면
 * 새로 만들지 않는다.</p>
 */
@Service
public class VisitAlertService {

    /** 같은 알림으로 묶는 시간 창 */
    private static final int DEDUP_MINUTES = 3;

    private final VisitAlertRepository repository;
    private final VisitAccessPolicy accessPolicy;
    private final VisitAuditService auditService;

    public VisitAlertService(VisitAlertRepository repository,
                             VisitAccessPolicy accessPolicy,
                             VisitAuditService auditService) {
        this.repository = repository;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
    }

    /** 인식 결과를 근거로 알림을 남긴다. */
    @Transactional
    public void raise(AlertType type, String gateCode, AiVerifyResponse ai,
                      Long visitId, String message) {
        OffsetDateTime since = OffsetDateTime.now().minusMinutes(DEDUP_MINUTES);
        boolean duplicated = repository.existsRecentOpen(
                type, gateCode, ai.plateNumber(), since);
        if (duplicated) {
            return;
        }
        String candidates = ai.candidates() == null ? null
                : ai.candidates().stream().limit(3)
                .collect(Collectors.joining(","));
        repository.save(VisitAlert.of(type, gateCode, ai.plateNumber(), visitId,
                message, ai.detectConfidence(), ai.ocrConfidence(), candidates));
    }

    /** 미처리 알림 목록. 급한 것부터 보여 준다. */
    @Transactional(readOnly = true)
    public List<AlertResponse> open(AppUserDetails staff) {
        accessPolicy.checkApprove(staff);
        return repository.findOpenOrdered().stream()
                .map(AlertResponse::from).toList();
    }

    /** 관리자가 알림을 확인 처리한다. */
    @Transactional
    public AlertResponse resolve(AppUserDetails staff, Long alertId, String note) {
        accessPolicy.checkApprove(staff);
        VisitAlert alert = repository.findById(alertId)
                .orElseThrow(() -> new BusinessException(ErrorCode.VISIT_NOT_FOUND,
                        "알림을 찾을 수 없습니다."));
        alert.resolve(staff.userId(), OffsetDateTime.now(), note);
        VisitAlert saved = repository.save(alert);
        auditService.record(AuditAction.MANUAL_PLATE, "ALERT", alertId, staff,
                "OPEN", "RESOLVED", note);
        return AlertResponse.from(saved);
    }

    /** 오늘의 알림 종류별 건수. 대시보드 상단 숫자에 쓴다. */
    @Transactional(readOnly = true)
    public List<Object[]> todaySummary(OffsetDateTime from) {
        return repository.countByTypeSince(from);
    }
}
