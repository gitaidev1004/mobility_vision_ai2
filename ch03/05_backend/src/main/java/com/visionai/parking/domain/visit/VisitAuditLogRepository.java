package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VisitAuditLogRepository extends JpaRepository<VisitAuditLog, Long> {

    List<VisitAuditLog> findByTargetTypeAndTargetIdOrderByCreatedAtAsc(
            String targetType, Long targetId);

    List<VisitAuditLog> findByActorIdAndCreatedAtBetweenOrderByCreatedAtDesc(
            Long actorId, OffsetDateTime from, OffsetDateTime to);

    @Query("select l.action, count(l) from VisitAuditLog l "
            + "where l.createdAt >= :from group by l.action order by count(l) desc")
    List<Object[]> countByActionSince(@Param("from") OffsetDateTime from);
}
