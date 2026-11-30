package tech.raxit.gatekeeper.gateway.analytics;

import jakarta.servlet.http.HttpServletRequest;
import lombok.Getter;
import lombok.Setter;
import tech.raxit.gatekeeper.contracts.analytics.AuthenticationOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayAnalyticsEvent;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayTimings;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Getter
public final class GatewayAnalyticsContext {

    private static final String ATTRIBUTE_NAME =
            GatewayAnalyticsContext.class.getName();

    // Event identification
    private final UUID eventId = UUID.randomUUID();
    private final Instant timestamp = Instant.now();
    private final long startedAt = System.nanoTime();
    private final String correlationId;
    private final String gatewayInstanceId;

    // HTTP request information
    private final String httpMethod;
    private final String protocol;

    // Organization and route
    private Long organizationId;
    private Long routeDatabaseId;
    private String routeId;
    private String routeName;
    private String routePattern;
    private Long configurationVersion;

    // HTTP response information
    @Setter
    private Integer upstreamStatusCode;

    @Setter
    private Long requestSizeBytes;

    @Setter
    private Long responseSizeBytes;

    // Authentication
    @Setter
    private AuthenticationOutcome authenticationOutcome =
            AuthenticationOutcome.NOT_EVALUATED;

    // Forwarding
    @Setter
    private boolean forwardingAttempted;

    @Setter
    private boolean upstreamResponseReceived;

    // Rate limiting
    @Setter
    private boolean rateLimited;

    @Setter
    private Long rateLimitLimit;

    @Setter
    private Long rateLimitRemaining;

    // Idempotency
    private Boolean idempotencyEnabled;

    @Setter
    private boolean idempotencyReplay;

    // Outcome
    @Setter
    private GatewayOutcome outcome = GatewayOutcome.UNKNOWN;

    // Individual operation timings
    private final Map<AnalyticsStage, Long> durations =
            new EnumMap<>(AnalyticsStage.class);

    private GatewayAnalyticsEvent completedEvent;

    public GatewayAnalyticsContext(
            HttpServletRequest request,
            String correlationId,
            String gatewayInstanceId
    ) {
        this.correlationId = Objects.requireNonNull(correlationId);
        this.gatewayInstanceId = Objects.requireNonNull(gatewayInstanceId);
        this.httpMethod = request.getMethod();
        this.protocol = request.getProtocol();
    }

    // Request attribute management
    public static void attach(
            HttpServletRequest request,
            GatewayAnalyticsContext context
    ) {
        request.setAttribute(ATTRIBUTE_NAME, context);
    }

    public static GatewayAnalyticsContext get(HttpServletRequest request) {
        Object attribute = request.getAttribute(ATTRIBUTE_NAME);

        if (attribute instanceof GatewayAnalyticsContext context) {
            return context;
        }

        return null;
    }

    // Route information
    public void recordRoute(GatewayRoute route) {

        recordOrganization(route.getOrganizationId());

        this.routeDatabaseId = route.getId();
        this.routeId = route.getRouteId();
        this.routeName = route.getName();
        this.routePattern = route.getPathPattern();
        this.configurationVersion = route.getConfigurationVersion();
        this.idempotencyEnabled = route.isIdempotencyEnabled();
    }

    // Timing management
    public void recordDuration(
            AnalyticsStage stage,
            long operationStartedAt
    ) {
        recordElapsedDuration(
                stage,
                System.nanoTime() - operationStartedAt
        );
    }

    public void recordElapsedDuration(
            AnalyticsStage stage,
            long durationNanos
    ) {
        durations.merge(
                stage,
                durationNanos,
                Long::sum
        );
    }


    public Long getDuration(AnalyticsStage stage) {
        return durations.get(stage);
    }


    public StageTimer startTimer(AnalyticsStage stage) {
        return new StageTimer(this, stage);
    }


    // Create immutable analytics event
    public GatewayAnalyticsEvent complete(int statusCode) {
        if (completedEvent != null) {
            return completedEvent;
        }

        long totalDurationNanos = System.nanoTime() - startedAt;
        Instant completedAt = Instant.now();
        GatewayTimings timings = new GatewayTimings(
                totalDurationNanos,
                getDuration(AnalyticsStage.GATEWAY),
                getDuration(AnalyticsStage.AUTHENTICATION),
                getDuration(AnalyticsStage.AUTHORIZATION),
                getDuration(AnalyticsStage.ROUTE_MATCHING),
                getDuration(AnalyticsStage.METHOD_VALIDATION),
                getDuration(AnalyticsStage.RATE_LIMIT),
                getDuration(AnalyticsStage.REQUEST_BODY_READ),
                getDuration(AnalyticsStage.TARGET_RESOLUTION),
                getDuration(AnalyticsStage.REQUEST_HEADER_TRANSFORMATION),
                getDuration(AnalyticsStage.IDEMPOTENCY_LOOKUP),
                getDuration(AnalyticsStage.UPSTREAM),
                getDuration(AnalyticsStage.IDEMPOTENCY_COMPLETION),
                getDuration(AnalyticsStage.RESPONSE_HEADER_TRANSFORMATION)
        );

        completedEvent = new GatewayAnalyticsEvent(
                eventId,
                GatewayAnalyticsEvent.CURRENT_SCHEMA_VERSION,
                correlationId,
                gatewayInstanceId,
                timestamp,
                completedAt,
                organizationId,
                routeDatabaseId,
                routeId,
                routeName,
                routePattern,
                configurationVersion,
                httpMethod,
                protocol,
                statusCode,
                upstreamStatusCode,
                requestSizeBytes,
                responseSizeBytes,
                authenticationOutcome,
                forwardingAttempted,
                upstreamResponseReceived,
                rateLimited,
                rateLimitLimit,
                rateLimitRemaining,
                idempotencyEnabled,
                idempotencyReplay,
                outcome,
                timings
        );

        return completedEvent;
    }

    // Automatically closing stage timer
    public static final class StageTimer implements AutoCloseable {

        private final GatewayAnalyticsContext context;
        private final AnalyticsStage stage;
        private final long startedAt;

        private boolean closed;

        private StageTimer(
                GatewayAnalyticsContext context,
                AnalyticsStage stage
        ) {
            this.context = context;
            this.stage = Objects.requireNonNull(stage);
            this.startedAt = System.nanoTime();
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }

            closed = true;
            context.recordDuration(stage, startedAt);
        }
    }

    public void recordOrganization(Long organizationId) {

        if (organizationId == null || organizationId <= 0) {
            throw new IllegalArgumentException(
                    "Organization ID must be positive"
            );
        }

        if (this.organizationId != null
                && !Objects.equals(this.organizationId, organizationId)) {

            throw new IllegalStateException(
                    "Analytics organization ID mismatch"
            );
        }

        this.organizationId = organizationId;
    }
}