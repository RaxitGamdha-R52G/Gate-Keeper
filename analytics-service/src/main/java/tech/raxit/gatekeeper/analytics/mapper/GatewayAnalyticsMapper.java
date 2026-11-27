package tech.raxit.gatekeeper.analytics.mapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tech.raxit.gatekeeper.analytics.document.GatewayAnalyticsDocument;
import tech.raxit.gatekeeper.contracts.analytics.GatewayAnalyticsEvent;

import java.time.Duration;
import java.time.Instant;

@Component
public class GatewayAnalyticsMapper {

    private final Duration retention;

    public GatewayAnalyticsMapper(
            @Value("${gatekeeper.analytics.retention}") Duration retention
    ) {
        if (retention.isZero() || retention.isNegative()) {
            throw new IllegalArgumentException(
                    "Analytics retention must be positive"
            );
        }

        this.retention = retention;
    }

    public GatewayAnalyticsDocument toDocument(GatewayAnalyticsEvent event) {
        Instant ingestedAt = Instant.now();

        return GatewayAnalyticsDocument.builder()

                // Event identification
                .eventId(event.eventId().toString())
                .schemaVersion(event.schemaVersion())
                .correlationId(event.correlationId())
                .gatewayInstanceId(event.gatewayInstanceId())
                .timestamp(event.timestamp())
                .completedAt(event.completedAt())

                // Organization and route
                .organizationId(event.organizationId())
                .routeDatabaseId(event.routeDatabaseId())
                .routeId(event.routeId())
                .routeName(event.routeName())
                .routePattern(event.routePattern())
                .configurationVersion(event.configurationVersion())

                // HTTP information
                .httpMethod(event.httpMethod())
                .protocol(event.protocol())
                .statusCode(event.statusCode())
                .upstreamStatusCode(event.upstreamStatusCode())
                .requestSizeBytes(event.requestSizeBytes())
                .responseSizeBytes(event.responseSizeBytes())

                // Authentication
                .authenticationOutcome(
                        event.authenticationOutcome()
                )

                // Forwarding
                .forwardingAttempted(
                        event.forwardingAttempted()
                )
                .upstreamResponseReceived(
                        event.upstreamResponseReceived()
                )

                // Rate limiting
                .rateLimited(event.rateLimited())
                .rateLimitLimit(event.rateLimitLimit())
                .rateLimitRemaining(event.rateLimitRemaining())

                // Idempotency
                .idempotencyEnabled(event.idempotencyEnabled())
                .idempotencyReplay(event.idempotencyReplay())

                // Outcome
                .outcome(event.outcome())

                // Performance
                .timings(event.timings())

                // Persistence metadata
                .ingestedAt(ingestedAt)
                .expiresAt(event.timestamp().plus(retention))

                .build();
    }
}