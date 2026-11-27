package tech.raxit.gatekeeper.analytics.dto.response;

import tech.raxit.gatekeeper.analytics.model.ProcessingMetric;

public record StageStatisticsResponse(
        ProcessingMetric metric,
        boolean derived,
        boolean individualStage,
        long sampleCount,
        double executionPercentage,
        double totalDurationMs,
        Double minimumMs,
        Double maximumMs,
        Double averageMs,
        Double standardDeviationMs,
        Double p50Ms,
        Double p75Ms,
        Double p90Ms,
        Double p95Ms,
        Double p99Ms,
        Double p999Ms,
        double averageContributionPerRequestMs,
        double contributionPercentage
) {
}