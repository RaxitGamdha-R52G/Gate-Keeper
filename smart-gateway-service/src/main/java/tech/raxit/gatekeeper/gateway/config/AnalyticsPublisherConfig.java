package tech.raxit.gatekeeper.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

@Configuration(proxyBeanMethods = false)
public class AnalyticsPublisherConfig {

    @Bean("analyticsPublisherExecutor")
    public ThreadPoolTaskExecutor analyticsPublisherExecutor(
            @Value("${gateway.analytics.publisher.core-pool-size}") int corePoolSize,
            @Value("${gateway.analytics.publisher.max-pool-size}") int maxPoolSize,
            @Value("${gateway.analytics.publisher.queue-capacity}") int queueCapacity,
            @Value("${gateway.analytics.publisher.shutdown-timeout-seconds}") int shutdownTimeoutSeconds
    ) {
        ThreadPoolTaskExecutor executor =
                new ThreadPoolTaskExecutor();

        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);

        executor.setThreadNamePrefix(
                "analytics-publisher-"
        );

        executor.setRejectedExecutionHandler(
                new ThreadPoolExecutor.AbortPolicy()
        );

        executor.setWaitForTasksToCompleteOnShutdown(true);

        executor.setAwaitTerminationSeconds(
                shutdownTimeoutSeconds
        );

        return executor;
    }
}