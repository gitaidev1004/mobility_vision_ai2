package com.visionai.parking.domain.charging.overstay;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface OverstayNotificationRepository
        extends JpaRepository<OverstayNotification, Long> {

    boolean existsBySessionIdAndStage(Long sessionId,
                                      OverstayNotification.Stage stage);

    Optional<OverstayNotification> findBySessionIdAndStage(
            Long sessionId, OverstayNotification.Stage stage);

    List<OverstayNotification> findBySessionIdOrderBySentAtAsc(Long sessionId);

    /** 아직 확인되지 않은 알림. 관리자 화면 상단의 배너에 쓴다. */
    @Query("select n from OverstayNotification n where n.ackedAt is null "
            + "order by n.sentAt desc")
    List<OverstayNotification> findPending();
}
