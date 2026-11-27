package tech.raxit.gatekeeper.analytics.document;

import lombok.Builder;
import lombok.Getter;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import tech.raxit.gatekeeper.contracts.analytics.AuthenticationOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayTimings;

import java.time.Instant;

@Getter
@Builder
@Document(collection = "gateway_access_events")
public class GatewayAnalyticsDocument {

    // Event identification
    @Id
    private String eventId;
    private int schemaVersion;
    private String correlationId;
    private String gatewayInstanceId;
    private Instant timestamp;
    private Instant completedAt;

    // Organization and route
    private Long organizationId;
    private Long routeDatabaseId;
    private String routeId;
    private String routeName;
    private String routePattern;
    private Long configurationVersion;

    // HTTP information
    private String httpMethod;
    private String protocol;
    private int statusCode;
    private Integer upstreamStatusCode;
    private Long requestSizeBytes;
    private Long responseSizeBytes;

    // Authentication
    private AuthenticationOutcome authenticationOutcome;

    // Forwarding
    private boolean forwardingAttempted;
    private boolean upstreamResponseReceived;

    // Rate limiting
    private boolean rateLimited;
    private Long rateLimitLimit;
    private Long rateLimitRemaining;

    // Idempotency
    private Boolean idempotencyEnabled;
    private boolean idempotencyReplay;

    // Outcome
    private GatewayOutcome outcome;

    // Performance
    private GatewayTimings timings;

    // Persistence metadata
    private Instant ingestedAt;
    private Instant expiresAt;
}