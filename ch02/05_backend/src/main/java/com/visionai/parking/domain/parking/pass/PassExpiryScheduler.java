package com.visionai.parking.domain.parking.pass;

import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 기간이 지난 정기권을 매일 새벽에 만료 처리한다.
 *
 * <p>새벽 4시로 잡은 이유는 주차장이 가장 한산한 시간이기 때문이다. 자정에
 * 돌리면 자정 직전에 들어온 차의 출차 처리와 겹쳐, 면제 판정 도중에 정기권
 * 상태가 바뀌는 일이 생길 수 있다.</p>
 */
@Component
public class PassExpiryScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(PassExpiryScheduler.class);

    private final SeasonPassService passService;

    public PassExpiryScheduler(SeasonPassService passService) {
        this.passService = passService;
    }

    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    public void expire() {
        int changed = passService.expireOutdated(LocalDate.now());
        log.info("정기권 만료 배치 완료: {}건", changed);
    }
}
