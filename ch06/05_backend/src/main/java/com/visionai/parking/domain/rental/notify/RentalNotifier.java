package com.visionai.parking.domain.rental.notify;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 담당자 알림 발송기.
 *
 * <p>이 교재에서는 로그로 남기는 것까지만 한다. 실제 서비스에서는 이 자리에
 * 사내 메신저나 문자 발송이 들어간다. 중요한 것은 알림을 보내는 지점이
 * 업무 로직 안에 흩어지지 않게 한곳으로 모으는 것이다. 그래야 "언제 알림이
 * 나가는가"를 코드 한 파일로 설명할 수 있다.</p>
 */
@Component
public class RentalNotifier {

    private static final Logger log = LoggerFactory.getLogger(RentalNotifier.class);

    /**
     * 알림을 보낸다.
     *
     * @param type       알림 종류
     * @param contractNo 계약 번호
     * @param message    한 줄 메시지
     */
    public void notify(NotificationType type, String contractNo, String message) {
        if (type.urgent()) {
            log.warn("[{}] {} — {}", type.label(), contractNo, message);
        } else {
            log.info("[{}] {} — {}", type.label(), contractNo, message);
        }
    }
}
