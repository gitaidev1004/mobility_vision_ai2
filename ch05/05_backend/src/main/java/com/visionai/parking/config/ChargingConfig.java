package com.visionai.parking.config;

import com.visionai.parking.ai.ChargerApiProperties;
import com.visionai.parking.domain.charging.occupancy.OverstayPolicy;
import com.visionai.parking.domain.charging.occupancy.OverstayPolicyTable;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

/**
 * 충전 업무 설정.
 *
 * <p>{@link OverstayPolicy} 를 빈으로 올리되, 판정 클래스 자체는 스프링을
 * 모른다. 애너테이션 하나 없는 순수 자바로 두었기 때문에 JDK 만으로
 * 경계값 28건을 0.1초에 돌릴 수 있다. 스프링은 그 객체를 만들어 주입할
 * 뿐이다. 프레임워크와 업무 규칙의 경계를 이렇게 긋는 것이 요점이다.</p>
 */
@Configuration
@EnableConfigurationProperties(ChargerApiProperties.class)
public class ChargingConfig {

    /**
     * 장기 점유 정책 테이블.
     *
     * <p>지금은 기본값을 쓴다. 충전소가 여러 곳이 되면 이 빈을 없애고
     * DB 에서 충전소별로 읽어 오게 바꾼다. 그때 판정 클래스는 한 줄도
     * 바뀌지 않는다.</p>
     */
    @Bean
    public OverstayPolicyTable overstayPolicyTable() {
        return OverstayPolicyTable.defaults();
    }

    @Bean
    public OverstayPolicy overstayPolicy(OverstayPolicyTable table) {
        return new OverstayPolicy(table);
    }

    /**
     * 충전기 호출에 타임아웃을 건다.
     *
     * <p>걸지 않으면 OS 기본값까지 기다린다. 리눅스에서 연결 타임아웃
     * 기본값은 2분이 넘고, 그동안 폴링 스레드가 통째로 묶인다. 충전기
     * 한 대가 전체 동기화를 멈추는 일이 여기서 생긴다.</p>
     */
    @Bean
    public RestClientCustomizer chargerRestClientCustomizer(
            ChargerApiProperties properties) {
        return builder -> {
            SimpleClientHttpRequestFactory factory =
                    new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout((int) properties.connectTimeout()
                    .toMillis());
            factory.setReadTimeout((int) properties.readTimeout().toMillis());
            builder.requestFactory(factory);
        };
    }
}
