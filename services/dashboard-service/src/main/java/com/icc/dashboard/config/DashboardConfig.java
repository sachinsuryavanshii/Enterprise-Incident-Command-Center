package com.icc.dashboard.config;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JCircuitBreakerFactory;
import org.springframework.cloud.circuitbreaker.resilience4j.Resilience4JConfigBuilder;
import org.springframework.cloud.client.circuitbreaker.Customizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

@Configuration
public class DashboardConfig {

    /**
     * After 5 calls with half of them failing the breaker opens for 10 seconds, so a service
     * that is down is not asked again for every request. A call that takes over 15 seconds
     * (matching OpenFeign read-timeout for live ServiceNow queries) counts as failed.
     */
    @Bean
    public Customizer<Resilience4JCircuitBreakerFactory> circuitBreakerSettings() {
        TimeLimiterConfig timeLimiter = TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofSeconds(15))
                .build();
        CircuitBreakerConfig cbConfig = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(10))
                .build();
        return factory -> {
            factory.getTimeLimiterRegistry().addConfiguration("incidents", timeLimiter);
            factory.getTimeLimiterRegistry().addConfiguration("major-incidents", timeLimiter);
            factory.getTimeLimiterRegistry().addConfiguration("problems", timeLimiter);
            factory.configureDefault(id -> new Resilience4JConfigBuilder(id)
                    .circuitBreakerConfig(cbConfig)
                    .timeLimiterConfig(timeLimiter)
                    .build());
        };
    }

    /** The threads that make the three calls at the same time. */
    @Bean(name = "dashboardExecutor", destroyMethod = "shutdown")
    public ExecutorService dashboardExecutor() {
        AtomicInteger counter = new AtomicInteger();
        return Executors.newFixedThreadPool(6, task -> {
            Thread thread = new Thread(task, "dashboard-call-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }
}
