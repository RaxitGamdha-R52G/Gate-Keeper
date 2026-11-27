package tech.raxit.gatekeeper.contracts.analytics;

public record GatewayTimings(
        long totalDurationNanos,
        Long gatewayDurationNanos,
        Long authenticationDurationNanos,
        Long authorizationDurationNanos,
        Long routeMatchingDurationNanos,
        Long methodValidationDurationNanos,
        Long rateLimitDurationNanos,
        Long requestBodyReadDurationNanos,
        Long targetResolutionDurationNanos,
        Long requestHeaderTransformationDurationNanos,
        Long idempotencyLookupDurationNanos,
        Long upstreamDurationNanos,
        Long idempotencyCompletionDurationNanos,
        Long responseHeaderTransformationDurationNanos
) {
}