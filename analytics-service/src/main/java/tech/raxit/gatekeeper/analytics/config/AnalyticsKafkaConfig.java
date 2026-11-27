package tech.raxit.gatekeeper.analytics.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.TopicConfig;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;

import tech.raxit.gatekeeper.analytics.exception.InvalidAnalyticsEventException;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class AnalyticsKafkaConfig {

    @Bean
    public NewTopic analyticsDeadLetterTopic(
            @Value("${gatekeeper.analytics.kafka.topic}") String analyticsTopic,
            @Value("${gatekeeper.analytics.kafka.dlt-partitions}") int partitions,
            @Value("${gatekeeper.analytics.kafka.dlt-replicas}") int replicas,
            @Value("${gatekeeper.analytics.kafka.dlt-min-isr}") int minInSyncReplicas,
            @Value("${gatekeeper.analytics.kafka.dlt-retention-ms}") long retentionMs
    ) {
        return TopicBuilder.name(analyticsTopic + ".DLT")
                .partitions(partitions)
                .replicas(replicas)
                .config(
                        TopicConfig.CLEANUP_POLICY_CONFIG,
                        TopicConfig.CLEANUP_POLICY_DELETE
                )
                .config(
                        TopicConfig.RETENTION_MS_CONFIG,
                        String.valueOf(retentionMs)
                )
                .config(
                        TopicConfig.MIN_IN_SYNC_REPLICAS_CONFIG,
                        String.valueOf(minInSyncReplicas)
                )
                .build();
    }

    @Bean
    public DeadLetterPublishingRecoverer analyticsDeadLetterPublishingRecoverer(
            KafkaTemplate<String, String> kafkaTemplate
    ) {
        DeadLetterPublishingRecoverer recoverer =
                new DeadLetterPublishingRecoverer(
                        kafkaTemplate,
                        (record, exception) ->
                                new TopicPartition(
                                        record.topic() + ".DLT",
                                        record.partition()
                                )
                );

        recoverer.setFailIfSendResultIsError(true);

        recoverer.setWaitForSendResultTimeout(
                Duration.ofSeconds(35)
        );

        return recoverer;
    }

    @Bean
    public DefaultErrorHandler analyticsErrorHandler(
            DeadLetterPublishingRecoverer recoverer,
            @Value("${gatekeeper.analytics.kafka.retry.initial-interval-ms}") long initialInterval,
            @Value("${gatekeeper.analytics.kafka.retry.multiplier}") double multiplier,
            @Value("${gatekeeper.analytics.kafka.retry.max-interval-ms}") long maxInterval,
            @Value("${gatekeeper.analytics.kafka.retry.max-attempts}") int maxRetries
    ) {
        ExponentialBackOffWithMaxRetries backOff =
                new ExponentialBackOffWithMaxRetries(
                        maxRetries
                );

        backOff.setInitialInterval(initialInterval);

        backOff.setMultiplier(multiplier);

        backOff.setMaxInterval(maxInterval);

        DefaultErrorHandler errorHandler =
                new DefaultErrorHandler(
                        recoverer,
                        backOff
                );

        errorHandler.addNotRetryableExceptions(
                InvalidAnalyticsEventException.class
        );

        errorHandler.setAckAfterHandle(true);

        return errorHandler;
    }
}