package tech.raxit.gatekeeper.analytics.dto.request;

import java.time.Instant;

public record AnalyticsFilter(
        Instant from,
        Instant to,
        Long organizationId,
        Long routeDatabaseId,
        String gatewayInstanceId,
        String httpMethod
) {
}