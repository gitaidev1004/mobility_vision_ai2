package com.visionai.parking.domain.visit;

import java.time.OffsetDateTime;
import java.util.List;

import com.visionai.parking.domain.visit.policy.VisitWindowPolicy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 허용 시간이 지나도록 들어오지 않은 예약을 닫는 야간 배치.
 *
 * <p>이 배치가 없으면 승인 대기 목록에 지난 예약이 계속 쌓인다. 두 달쯤
 * 지나면 관리사무소 화면이 쓸모없어지고, 입주민의 '내 예약' 목록에도
 * 지난 건이 섞여 어느 것이 유효한지 알 수 없게 된다.</p>
 *
 * <p>한 시간마다 도는 이유는 월 단위로 돌리면 통계가 한 달 내내 틀리기
 * 때문이다. 대상이 적어 한 시간에 한 번이어도 부담이 없다.</p>
 */
@Component
public class VisitExpireJob {

    private static final Logger log = LoggerFactory.getLogger(VisitExpireJob.class);

    private final VisitReservationRepository repository;
    private final VisitWindowPolicy windowPolicy;

    public VisitExpireJob(VisitReservationRepository repository,
                          VisitWindowPolicy windowPolicy) {
        this.repository = repository;
        this.windowPolicy = windowPolicy;
    }

    @Scheduled(cron = "0 5 * * * *")
    @Transactional
    public void expireStale() {
        OffsetDateTime threshold = OffsetDateTime.now()
                .minusMinutes(windowPolicy.rules().graceMinutes());
        List<VisitReservation> stale = repository.findStale(threshold);
        stale.forEach(VisitReservation::expire);
        if (!stale.isEmpty()) {
            repository.saveAll(stale);
            log.info("기간이 지난 방문 예약 {}건을 만료 처리했다", stale.size());
        }
    }
}
