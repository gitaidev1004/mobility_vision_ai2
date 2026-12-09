package com.visionai.parking.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * AI 서버 호출에 쓰는 전용 스레드 풀.
 *
 * <p>추론 호출은 한 건에 수십에서 수백 밀리초가 걸린다. 톰캣의 요청 처리
 * 스레드로 그 대기를 하면, 추론 서버가 느려지는 순간 웹 요청 스레드가 모두
 * 묶여 대시보드 조회까지 멎는다. 추론 호출만 따로 풀을 쓰게 하면 느려지는
 * 범위가 추론 기능 안으로 한정된다.</p>
 *
 * <p>큐를 짧게(50) 둔 것도 의도다. 큐가 길면 요청이 쌓이기만 하고 응답은
 * 점점 늦어진다. 차단기 앞에서 10초 뒤에 열리는 것보다, 빨리 실패하고
 * 재촬영을 요구하는 편이 낫다. 큐가 넘치면 호출한 쪽에서 직접 처리하도록
 * {@code CallerRunsPolicy} 를 써서 밀어내기 대신 속도를 늦춘다.</p>
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = "aiExecutor")
    public Executor aiExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("ai-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        executor.initialize();
        return executor;
    }
}
