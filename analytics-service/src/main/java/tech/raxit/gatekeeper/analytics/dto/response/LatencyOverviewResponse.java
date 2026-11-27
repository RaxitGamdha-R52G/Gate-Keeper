package tech.raxit.gatekeeper.analytics.dto.response;

import tech.raxit.gatekeeper.analytics.model.LatencyMetric;

import java.time.Instant;

public record LatencyOverviewResponse(
        Instant from,
        Instant to,
        LatencyMetric metric,
        long sampleCount,
        Double minimumMs,
        Double maximumMs,
        Double averageMs,
        Double standardDeviationMs,
        Double p50Ms,
        Double p75Ms,
        Double p90Ms,
        Double p95Ms,
        Double p99Ms,
        Double p999Ms
) {
}