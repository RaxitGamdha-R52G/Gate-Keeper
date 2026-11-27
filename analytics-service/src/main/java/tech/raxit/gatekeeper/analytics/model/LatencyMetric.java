package tech.raxit.gatekeeper.analytics.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum LatencyMetric {

    TOTAL("timings.totalDurationNanos"),

    GATEWAY("timings.gatewayDurationNanos"),

    AUTHENTICATION("timings.authenticationDurationNanos"),

    AUTHORIZATION("timings.authorizationDurationNanos"),

    ROUTE_MATCHING("timings.routeMatchingDurationNanos"),

    METHOD_VALIDATION("timings.methodValidationDurationNanos"),

    RATE_LIMIT("timings.rateLimitDurationNanos"),

    REQUEST_BODY_READ("timings.requestBodyReadDurationNanos"),

    TARGET_RESOLUTION("timings.targetResolutionDurationNanos"),

    REQUEST_HEADER_TRANSFORMATION("timings.requestHeaderTransformationDurationNanos"),

    IDEMPOTENCY_LOOKUP("timings.idempotencyLookupDurationNanos"),

    UPSTREAM("timings.upstreamDurationNanos"),

    IDEMPOTENCY_COMPLETION("timings.idempotencyCompletionDurationNanos"),

    RESPONSE_HEADER_TRANSFORMATION("timings.responseHeaderTransformationDurationNanos");

    private final String fieldPath;
}