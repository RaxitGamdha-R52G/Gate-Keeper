package tech.raxit.gatekeeper.analytics.consumer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tech.raxit.gatekeeper.analytics.exception.InvalidAnalyticsEventException;
import tech.raxit.gatekeeper.analytics.service.AnalyticsIngestionService;
import tech.raxit.gatekeeper.analytics.validator.GatewayAnalyticsValidator;
import tech.raxit.gatekeeper.contracts.analytics.GatewayAnalyticsEvent;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayAnalyticsConsumer {

    private final ObjectMapper objectMapper;
    private final GatewayAnalyticsValidator validator;
    private final AnalyticsIngestionService ingestionService;

    @KafkaListener(
            id = "gatewayAnalyticsListener",
            topics = "${gatekeeper.analytics.kafka.topic}",
            groupId = "${gatekeeper.analytics.kafka.group-id}"
    )
    public void consume(ConsumerRecord<String, String> record) {
        GatewayAnalyticsEvent event = deserialize(record.value());

        validator.validate(event);

        validateRecordKey(record, event);

        boolean inserted = ingestionService.ingest(event);

        if (inserted) {
            log.debug("""
                    Analytics event persisted: \
                    eventId={}, \
                    correlationId={}, \
                    organizationId={}, \
                    routeId={}, \
                    partition={}, \
                    offset={}
                    """, event.eventId(), event.correlationId(), event.organizationId(),
                    event.routeId(), record.partition(), record.offset());

        } else {
            log.debug("""
                    Duplicate analytics event ignored: \
                    eventId={}, \
                    partition={}, \
                    offset={}
                    """, event.eventId(), record.partition(), record.offset());
        }
    }

    private GatewayAnalyticsEvent deserialize(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new InvalidAnalyticsEventException("Analytics event payload is empty");
        }

        try {
            return objectMapper.readValue(payload, GatewayAnalyticsEvent.class);

        } catch (JacksonException exception) {
            throw new InvalidAnalyticsEventException("Unable to deserialize analytics event", exception);
        }
    }

    private void validateRecordKey(
            ConsumerRecord<String, String> record,
            GatewayAnalyticsEvent event
    ) {
        String expectedKey = event.eventId().toString();

        if (!expectedKey.equals(record.key())) {
            throw new InvalidAnalyticsEventException("Kafka record key does not match event ID");
        }
    }
}