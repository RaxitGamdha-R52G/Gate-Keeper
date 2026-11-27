package tech.raxit.gatekeeper.analytics.dto.response;

import tech.raxit.gatekeeper.analytics.model.ProcessingMetric;

import java.time.Instant;
import java.util.List;

public record ProcessingOverviewResponse(
        Instant from,
        Instant to,
        long totalRequests,
        List<StageStatisticsResponse> stages,
        ProcessingMetric largestMeasuredContributor
) {
}