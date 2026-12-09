package com.visionai.parking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

/**
 * 전기차 충전 구역 장기 점유 관리 서버.
 *
 * <p>JVM 기본 시간대를 UTC 로 고정한다. 서버가 어디에 놓이든 저장되는
 * 시각이 같아야 하기 때문이다. 화면에 보일 때만 Asia/Seoul 로 바꾼다.
 * 이 한 줄이 없으면 개발 노트북과 운영 서버의 시간대가 달라, 체류
 * 시간이 아홉 시간씩 어긋나는 일이 생긴다.</p>
 */
@SpringBootApplication
public class ChargingApplication {

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(ChargingApplication.class, args);
    }
}
