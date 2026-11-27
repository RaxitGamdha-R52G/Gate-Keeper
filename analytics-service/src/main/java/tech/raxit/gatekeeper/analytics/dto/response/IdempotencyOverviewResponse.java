package tech.raxit.gatekeeper.analytics.dto.response;

import java.time.Instant;

public record IdempotencyOverviewResponse(
        Instant from,
        Instant to,
        long totalRequests,
        long enabledRouteRequests,
        long disabledRouteRequests,
        long unknownConfigurationRequests,
        long lookupAttempts,
        long enabledLookupAttempts,
        long disabledLookupAttempts,
        long replayedRequests,
        long conflictingRequests,
        long inProgressRejections,
        long invalidKeyRejections,
        long authenticationRequiredRejections,
        long lookupInfrastructureFailures,
        long completionInfrastructureFailures,
        long completionAttempts,
        long upstreamCallsAvoided,
        double replayRate,
        double overallReplayRate,
        double conflictRate,
        double inProgressRejectionRate
) {
}