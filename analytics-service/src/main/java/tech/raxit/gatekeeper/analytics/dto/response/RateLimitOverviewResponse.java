package tech.raxit.gatekeeper.analytics.dto.response;

import java.time.Instant;

public record RateLimitOverviewResponse(
        Instant from,
        Instant to,
        long totalRequests,
        long evaluationAttempts,
        long notEvaluatedRequests,
        long skippedEvaluations,
        long enforcedEvaluations,
        long allowedRequests,
        long rejectedRequests,
        long infrastructureFailures,
        double rejectionRate,
        double allowanceRate,
        double infrastructureFailureRate,
        long utilizationSampleCount,
        Double minimumObservedUtilizationPercentage,
        Double maximumObservedUtilizationPercentage,
        Double averageObservedUtilizationPercentage
) {
}