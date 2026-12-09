package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.security.AppUserDetails;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 감사 로그를 남긴다.
 *
 * <p>{@code REQUIRES_NEW} 로 트랜잭션을 따로 연다. 업무 처리가 뒤에서
 * 실패해 롤백되더라도 '누가 무엇을 시도했는지'는 남겨야 하기 때문이다.
 * 권한이 없는 접근 시도처럼, 실패했기 때문에 더 남겨야 하는 기록도 있다.</p>
 *
 * <p>대신 감사 로그 쓰기가 실패해도 업무 처리는 계속되게 한다. 로그를
 * 남기지 못했다고 입주민의 예약을 막을 이유는 없다. 로그 실패는 별도
 * 경고로 남겨 운영자가 알아채게 한다.</p>
 */
@Service
public class VisitAuditService {

    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(VisitAuditService.class);

    private final VisitAuditLogRepository repository;

    public VisitAuditService(VisitAuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditAction action, String targetType, Long targetId,
                       AppUserDetails actor, String before, String after,
                       String note) {
        try {
            repository.save(VisitAuditLog.of(action, targetType, targetId,
                    actor == null ? 0L : actor.userId(),
                    actor == null ? "ANONYMOUS" : actor.role().name(),
                    trim(before), trim(after), trim(note), OffsetDateTime.now()));
        } catch (RuntimeException ex) {
            log.error("감사 로그를 남기지 못했다: action={} target={}/{}",
                    action, targetType, targetId, ex);
        }
    }

    /** 한 예약의 변경 내역을 시간순으로 돌려준다. */
    @Transactional(readOnly = true)
    public List<VisitAuditLog> historyOf(String targetType, Long targetId) {
        return repository.findByTargetTypeAndTargetIdOrderByCreatedAtAsc(
                targetType, targetId);
    }

    /** 컬럼 길이를 넘는 값은 잘라 넣는다. 로그 때문에 업무가 멈추면 안 된다. */
    private String trim(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 500 ? value : value.substring(0, 497) + "...";
    }
}
