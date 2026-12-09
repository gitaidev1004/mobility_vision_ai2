package com.visionai.parking;

import com.visionai.parking.ai.AiProperties;
import com.visionai.parking.domain.visit.policy.VisitWindowPolicy;
import com.visionai.parking.domain.visit.policy.VisitWindowRules;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * 아파트 방문 차량 예약·입주민 주차 관리 서버.
 *
 * <pre>
 * ./gradlew bootRun
 * </pre>
 */
@SpringBootApplication
@EnableConfigurationProperties(AiProperties.class)
public class VisitManagementApplication {

    public static void main(String[] args) {
        SpringApplication.run(VisitManagementApplication.class, args);
    }

    /**
     * 방문 허용 시간 정책을 빈으로 등록한다.
     *
     * <p>정책 클래스 자체는 스프링을 모른다. 설정값을 읽어 넣는 일은
     * 여기서만 한다. 단지마다 유예가 다르므로 yml 로 뺐고, 값을 바꾸면
     * 재배포 없이 재시작만으로 반영된다.</p>
     */
    @Bean
    public VisitWindowPolicy visitWindowPolicy(
            @Value("${visit.grace-minutes:30}") int graceMinutes,
            @Value("${visit.max-stay-minutes:360}") int maxStayMinutes,
            @Value("${visit.max-window-hours:12}") int maxWindowHours,
            @Value("${visit.min-lead-minutes:0}") int minLeadMinutes) {
        return new VisitWindowPolicy(new VisitWindowRules(
                graceMinutes, maxStayMinutes, maxWindowHours, minLeadMinutes));
    }
}
