package com.visionai.parking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 렌터카 인수·반납 자동화 서비스 진입점.
 *
 * <p>1장에서 만든 공통 모듈(ApiResponse, BusinessException, GlobalExceptionHandler,
 * PlateNumbers)을 그대로 쓰고, 이 장의 도메인은 {@code domain.rental} 아래에만 둔다.</p>
 */
@SpringBootApplication
public class RentalApplication {

    public static void main(String[] args) {
        SpringApplication.run(RentalApplication.class, args);
    }
}
