package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 누가·언제·무엇을·어떻게 바꿨는지를 남기는 감사 로그.
 *
 * <p>BaseTimeEntity 를 상속하지 않는다. 감사 로그는 만들어진 뒤 절대
 * 바뀌지 않아야 하므로 updated_at 이 있으면 오히려 혼란스럽다. 수정
 * 경로가 없다는 것을 타입으로 선언하는 셈이다.</p>
 *
 * <p>이전 값과 이후 값을 문자열로 담는다. 컬럼마다 타입을 맞추려 들면
 * 로그 테이블이 업무 테이블을 그대로 베끼게 되고, 업무 테이블이 바뀔
 * 때마다 로그도 따라 바뀌어야 한다.</p>
 */
@Entity
@Table(name = "visit_audit_log")
public class VisitAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "audit_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 30)
    private AuditAction action;

    /** 대상 종류: VISIT, VEHICLE, ALERT */
    @Column(name = "target_type", nullable = false, length = 20)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "actor_id", nullable = false)
    private Long actorId;

    @Column(name = "actor_role", nullable = false, length = 20)
    private String actorRole;

    @Column(name = "before_value", length = 500)
    private String beforeValue;

    @Column(name = "after_value", length = 500)
    private String afterValue;

    @Column(name = "note", length = 200)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected VisitAuditLog() {
    }

    public static VisitAuditLog of(AuditAction action, String targetType,
                                   Long targetId, Long actorId, String actorRole,
                                   String beforeValue, String afterValue,
                                   String note, OffsetDateTime when) {
        VisitAuditLog log = new VisitAuditLog();
        log.action = action;
        log.targetType = targetType;
        log.targetId = targetId;
        log.actorId = actorId;
        log.actorRole = actorRole;
        log.beforeValue = beforeValue;
        log.afterValue = afterValue;
        log.note = note;
        log.createdAt = when;
        return log;
    }

    public Long getId() {
        return id;
    }

    public AuditAction getAction() {
        return action;
    }

    public String getTargetType() {
        return targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public Long getActorId() {
        return actorId;
    }

    public String getActorRole() {
        return actorRole;
    }

    public String getBeforeValue() {
        return beforeValue;
    }

    public String getAfterValue() {
        return afterValue;
    }

    public String getNote() {
        return note;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }
}
