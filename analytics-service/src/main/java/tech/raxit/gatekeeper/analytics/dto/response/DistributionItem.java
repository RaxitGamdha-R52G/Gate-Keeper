package tech.raxit.gatekeeper.analytics.dto.response;

public record DistributionItem<T>(
        T value,
        long count,
        double percentage
) {
}