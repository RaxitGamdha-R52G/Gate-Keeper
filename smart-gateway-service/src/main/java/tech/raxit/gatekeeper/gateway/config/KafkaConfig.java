package tech.raxit.gatekeeper.gateway.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    @Bean
    public NewTopic gatewayConfigurationTopic(
            @Value("${gateway.kafka.configuration-topic}") String topic
    ) {
        return TopicBuilder.name(topic)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic gatewayAnalyticsTopic(
            @Value("${gateway.kafka.analytics-topic}") String topicName,
            @Value("${gateway.kafka.analytics-partitions}") int partitions,
            @Value("${gateway.kafka.analytics-replicas}") int replicas,
            @Value("${gateway.kafka.analytics-min-insync-replicas}") int minInSyncReplicas,
            @Value("${gateway.kafka.analytics-retention-ms}") long retentionMs
    ) {
        return TopicBuilder.name(topicName)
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
}
