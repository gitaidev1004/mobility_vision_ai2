package com.visionai.parking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * AI 스마트 주차장 통합 관리 시스템 진입점.
 *
 * <p>{@code @EnableScheduling} 을 켜 둔 이유는 정기권 만료 배치 때문이다.
 * 기간이 지난 정기권을 EXPIRED 로 내려 두지 않으면, 같은 차량의 새 정기권을
 * 등록할 때 배타 제약이 지난 정기권과 겹친다고 거부한다.</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class ParkingApplication {

    public static void main(String[] args) {
        SpringApplication.run(ParkingApplication.class, args);
    }
}
