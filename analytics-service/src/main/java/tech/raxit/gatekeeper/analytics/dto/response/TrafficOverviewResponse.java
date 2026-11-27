package tech.raxit.gatekeeper.analytics.dto.response;

import java.time.Instant;

public record TrafficOverviewResponse(
        Instant from,
        Instant to,
        long totalRequests,
        long informationalResponses,
        long successfulResponses,
        long redirectResponses,
        long clientErrors,
        long serverErrors,
        long successfulRequests,
        long failedRequests,
        double successRate,
        double errorRate,
        double averageRequestsPerSecond,
        double averageRequestsPerMinute
) {
}