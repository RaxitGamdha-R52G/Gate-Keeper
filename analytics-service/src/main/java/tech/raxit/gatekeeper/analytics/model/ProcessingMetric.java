package tech.raxit.gatekeeper.analytics.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ProcessingMetric {

    TOTAL(LatencyMetric.TOTAL, false),

    GATEWAY(LatencyMetric.GATEWAY, false),

    AUTHENTICATION(LatencyMetric.AUTHENTICATION, true),

    AUTHORIZATION(LatencyMetric.AUTHORIZATION, true),

    ROUTE_MATCHING(LatencyMetric.ROUTE_MATCHING, true),

    METHOD_VALIDATION(LatencyMetric.METHOD_VALIDATION, true),

    RATE_LIMIT(LatencyMetric.RATE_LIMIT, true),

    REQUEST_BODY_READ(LatencyMetric.REQUEST_BODY_READ, true),

    TARGET_RESOLUTION(LatencyMetric.TARGET_RESOLUTION, true),

    REQUEST_HEADER_TRANSFORMATION(LatencyMetric.REQUEST_HEADER_TRANSFORMATION, true),

    IDEMPOTENCY_LOOKUP(LatencyMetric.IDEMPOTENCY_LOOKUP, true),

    UPSTREAM(LatencyMetric.UPSTREAM, true),

    IDEMPOTENCY_COMPLETION(LatencyMetric.IDEMPOTENCY_COMPLETION, true),

    RESPONSE_HEADER_TRANSFORMATION(LatencyMetric.RESPONSE_HEADER_TRANSFORMATION, true),

    EXCLUSIVE_GATEWAY(null, false),

    NON_UPSTREAM(null, false),

    OUTSIDE_GATEWAY(null, false),

    UNACCOUNTED_GATEWAY(null, false);

    private final LatencyMetric latencyMetric;
    private final boolean individualStage;

    public boolean isDerived() {
        return latencyMetric == null;
    }
}