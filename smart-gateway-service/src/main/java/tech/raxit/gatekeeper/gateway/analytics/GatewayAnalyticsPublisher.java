package tech.raxit.gatekeeper.gateway.analytics;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import tech.raxit.gatekeeper.contracts.analytics.GatewayAnalyticsEvent;

import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.LongAdder;

@Slf4j
@Component
public class GatewayAnalyticsPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final Executor executor;
    private final String topicName;

    private final LongAdder submittedEvents = new LongAdder();
    private final LongAdder publishedEvents = new LongAdder();
    private final LongAdder failedEvents = new LongAdder();
    private final LongAdder rejectedEvents = new LongAdder();

    public GatewayAnalyticsPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Qualifier("analyticsPublisherExecutor") Executor executor,
            @Value("${gateway.kafka.analytics-topic}") String topicName
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.executor = executor;
        this.topicName = topicName;
    }

    public void publish(GatewayAnalyticsEvent event) {
        try {
            executor.execute(
                    () -> publishInternal(event)
            );
            submittedEvents.increment();

        } catch (RejectedExecutionException exception) {
            rejectedEvents.increment();

            log.warn(
                    """
                    Analytics event rejected: \
                    eventId={}, \
                    correlationId={}, \
                    reason=EXECUTOR_REJECTED
                    """,
                    event.eventId(),
                    event.correlationId()
            );
        }
    }

    private void publishInternal(GatewayAnalyticsEvent event) {
        try {
            String key = resolvePartitionKey(event);

            String payload =
                    objectMapper.writeValueAsString(event);

            kafkaTemplate.send(
                    topicName,
                    key,
                    payload

            ).whenComplete((result, exception) -> {

                if (exception != null) {

                    failedEvents.increment();

                    log.error(
                            """
                            Analytics publication failed: \
                            eventId={}, \
                            correlationId={}, \
                            topic={}
                            """,
                            event.eventId(),
                            event.correlationId(),
                            topicName,
                            exception
                    );

                    return;
                }

                publishedEvents.increment();

                var metadata = result.getRecordMetadata();

                log.debug(
                        """
                        Analytics event published: \
                        eventId={}, \
                        correlationId={}, \
                        topic={}, \
                        partition={}, \
                        offset={}
                        """,
                        event.eventId(),
                        event.correlationId(),
                        metadata.topic(),
                        metadata.partition(),
                        metadata.offset()
                );
            });

        } catch (Exception exception) {

            failedEvents.increment();

            log.error(
                    """
                    Analytics publication failed before acknowledgement: \
                    eventId={}, \
                    correlationId={}, \
                    topic={}
                    """,
                    event.eventId(),
                    event.correlationId(),
                    topicName,
                    exception
            );
        }
    }

    private String resolvePartitionKey(GatewayAnalyticsEvent event) {
        return event.eventId().toString();
    }

    public long getSubmittedEvents() {
        return submittedEvents.sum();
    }

    public long getPublishedEvents() {
        return publishedEvents.sum();
    }

    public long getFailedEvents() {
        return failedEvents.sum();
    }

    public long getRejectedEvents() {

        return rejectedEvents.sum();
    }
}