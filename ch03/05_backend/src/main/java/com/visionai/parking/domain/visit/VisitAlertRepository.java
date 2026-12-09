package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VisitAlertRepository extends JpaRepository<VisitAlert, Long> {

    /** 같은 차가 연달아 찍혔을 때 알림을 겹쳐 만들지 않기 위한 검사. */
    @Query("select count(a) > 0 from VisitAlert a where a.alertType = :type "
            + "and a.gateCode = :gateCode and a.plateNumber = :plateNumber "
            + "and a.resolved = false and a.createdAt >= :since")
    boolean existsRecentOpen(@Param("type") AlertType type,
                             @Param("gateCode") String gateCode,
                             @Param("plateNumber") String plateNumber,
                             @Param("since") OffsetDateTime since);

    /** 미처리 알림을 급한 순서로. 같은 등급이면 오래된 것이 먼저다. */
    @Query("select a from VisitAlert a where a.resolved = false "
            + "order by a.alertType asc, a.createdAt asc")
    List<VisitAlert> findOpenOrdered();

    @Query("select a.alertType, count(a) from VisitAlert a "
            + "where a.createdAt >= :from group by a.alertType")
    List<Object[]> countByTypeSince(@Param("from") OffsetDateTime from);

    List<VisitAlert> findByPlateNumberOrderByCreatedAtDesc(String plateNumber);
}
