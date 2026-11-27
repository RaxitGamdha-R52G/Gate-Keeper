package tech.raxit.gatekeeper.analytics.dto.response;

import tech.raxit.gatekeeper.analytics.model.DistributionMetric;

import java.time.Instant;
import java.util.List;

public record DistributionResponse<T>(
        Instant from,
        Instant to,
        DistributionMetric metric,
        long sampleCount,
        List<DistributionItem<T>> items
) {
}