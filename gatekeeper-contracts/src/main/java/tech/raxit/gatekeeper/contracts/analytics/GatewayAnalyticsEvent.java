package tech.raxit.gatekeeper.contracts.analytics;

import java.time.Instant;
import java.util.UUID;

public record GatewayAnalyticsEvent(

        // Event identification
        UUID eventId,
        int schemaVersion,
        String correlationId,
        String gatewayInstanceId,
        Instant timestamp,
        Instant completedAt,

        // Organization and route
        Long organizationId,
        Long routeDatabaseId,
        String routeId,
        String routeName,
        String routePattern,
        Long configurationVersion,

        // HTTP information
        String httpMethod,
        String protocol,
        int statusCode,
        Integer upstreamStatusCode,
        Long requestSizeBytes,
        Long responseSizeBytes,

        // Authentication
        AuthenticationOutcome authenticationOutcome,

        // Forwarding
        boolean forwardingAttempted,
        boolean upstreamResponseReceived,

        // Rate limiting
        boolean rateLimited,
        Long rateLimitLimit,
        Long rateLimitRemaining,

        // Idempotency
        Boolean idempotencyEnabled,
        boolean idempotencyReplay,

        // Outcome
        GatewayOutcome outcome,

        // Performance
        GatewayTimings timings
) {

    public static final int CURRENT_SCHEMA_VERSION = 1;
}