package com.visionai.parking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 주차·차량 관리 공통 백엔드 애플리케이션 진입점.
 *
 * <p>이 서버는 업무 처리와 데이터 저장을 담당하고, 이미지 분석은
 * FastAPI AI 추론 서버에 맡긴다. 두 서버의 책임을 분리해 두면 모델을
 * 교체해도 업무 로직을 건드리지 않는다.</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ParkingCommonApplication {

    public static void main(String[] args) {
        SpringApplication.run(ParkingCommonApplication.class, args);
    }
}
