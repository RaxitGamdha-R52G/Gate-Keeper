package tech.raxit.gatekeeper.analytics.service;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import tech.raxit.gatekeeper.analytics.dto.request.AnalyticsFilter;
import tech.raxit.gatekeeper.analytics.dto.response.*;
import tech.raxit.gatekeeper.analytics.exception.InvalidAnalyticsQueryException;
import tech.raxit.gatekeeper.analytics.model.DistributionMetric;
import tech.raxit.gatekeeper.analytics.model.LatencyMetric;
import tech.raxit.gatekeeper.analytics.model.ProcessingMetric;
import tech.raxit.gatekeeper.analytics.repository.AnalyticsQueryRepository;
import tech.raxit.gatekeeper.analytics.validator.AnalyticsQueryValidator;
import tech.raxit.gatekeeper.contracts.analytics.AuthenticationOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;

import java.time.Duration;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class AnalyticsQueryService {

    private final AnalyticsQueryRepository queryRepository;
    private final AnalyticsQueryValidator queryValidator;

    public TrafficOverviewResponse getTrafficOverview(AnalyticsFilter filter) {
        queryValidator.validate(filter);

        AnalyticsQueryRepository.TrafficCounts counts =
                queryRepository.getTrafficCounts(filter);

        long totalRequests = counts.totalRequests();

        long successfulRequests =
                counts.successfulResponses()
                        + counts.redirectResponses();

        long failedRequests =
                counts.clientErrors()
                        + counts.serverErrors();

        double successRate = calculatePercentage(
                successfulRequests,
                totalRequests
        );

        double errorRate = calculatePercentage(
                failedRequests,
                totalRequests
        );

        Duration duration = Duration.between(
                filter.from(),
                filter.to()
        );

        double durationSeconds =
                duration.getSeconds()
                        + duration.getNano()
                        / 1_000_000_000.0;

        double averageRequestsPerSecond =
                totalRequests / durationSeconds;

        double averageRequestsPerMinute =
                averageRequestsPerSecond * 60.0;

        return new TrafficOverviewResponse(
                filter.from(),
                filter.to(),
                totalRequests,
                counts.informationalResponses(),
                counts.successfulResponses(),
                counts.redirectResponses(),
                counts.clientErrors(),
                counts.serverErrors(),
                successfulRequests,
                failedRequests,
                successRate,
                errorRate,
                averageRequestsPerSecond,
                averageRequestsPerMinute
        );
    }

    private double calculatePercentage(
            long count,
            long total
    ) {
        if (total == 0) {
            return 0.0;
        }

        return ((double) count / total) * 100.0;
    }

    public LatencyOverviewResponse getLatencyOverview(AnalyticsFilter filter) {
        return getLatencyOverview(
                filter,
                LatencyMetric.TOTAL
        );
    }

    public LatencyOverviewResponse getLatencyOverview(
            AnalyticsFilter filter,
            LatencyMetric metric
    ) {
        queryValidator.validate(filter);

        if (metric == null) {
            throw new InvalidAnalyticsQueryException(
                    "Latency metric is required"
            );
        }

        AnalyticsQueryRepository.LatencyStatistics statistics =
                queryRepository.getLatencyStatistics(
                        filter,
                        metric
                );

        List<Double> percentiles = statistics.percentilesNanos();

        return new LatencyOverviewResponse(
                filter.from(),
                filter.to(),
                metric,
                statistics.sampleCount(),
                toMilliseconds(
                        statistics.minimumNanos()
                ),
                toMilliseconds(
                        statistics.maximumNanos()
                ),
                toMilliseconds(
                        statistics.averageNanos()
                ),
                toMilliseconds(
                        statistics.standardDeviationNanos()
                ),
                getPercentileMs(percentiles, 0),
                getPercentileMs(percentiles, 1),
                getPercentileMs(percentiles, 2),
                getPercentileMs(percentiles, 3),
                getPercentileMs(percentiles, 4),
                getPercentileMs(percentiles, 5)
        );
    }

    private Double toMilliseconds(Number nanoseconds) {
        if (nanoseconds == null) {
            return null;
        }

        return nanoseconds.doubleValue() / 1_000_000.0;
    }

    private Double getPercentileMs(
            List<Double> percentiles,
            int index
    ) {
        if (percentiles == null || index >= percentiles.size()) {
            return null;
        }

        return toMilliseconds(
                percentiles.get(index)
        );
    }

    public DistributionResponse<Integer> getHttpStatusDistribution(AnalyticsFilter filter) {
        return getDistribution(
                filter,
                DistributionMetric.HTTP_STATUS,
                value -> ((Number) value).intValue()
        );
    }

    public DistributionResponse<Integer> getUpstreamStatusDistribution(AnalyticsFilter filter) {
        return getDistribution(
                filter,
                DistributionMetric.UPSTREAM_STATUS,
                value -> ((Number) value).intValue()
        );
    }

    public DistributionResponse<GatewayOutcome> getGatewayOutcomeDistribution(AnalyticsFilter filter) {
        return getDistribution(
                filter,
                DistributionMetric.GATEWAY_OUTCOME,
                value -> GatewayOutcome.valueOf(
                        value.toString()
                )
        );
    }

    public DistributionResponse<AuthenticationOutcome> getAuthenticationOutcomeDistribution(AnalyticsFilter filter) {
        return getDistribution(
                filter,
                DistributionMetric.AUTHENTICATION_OUTCOME,
                value -> AuthenticationOutcome.valueOf(
                        value.toString()
                )
        );
    }

    private <T> DistributionResponse<T> getDistribution(
            AnalyticsFilter filter,
            DistributionMetric metric,
            Function<Object, T> valueMapper
    ) {
        queryValidator.validate(filter);

        List<AnalyticsQueryRepository.DistributionCount> counts =
                queryRepository.getDistributionCounts(
                        filter,
                        metric
                );

        long sampleCount = counts.stream()
                .mapToLong(
                        AnalyticsQueryRepository.DistributionCount::count
                )
                .sum();

        List<DistributionItem<T>> items = counts.stream()
                .map(count -> new DistributionItem<>(
                        valueMapper.apply(
                                count.value()
                        ),
                        count.count(),
                        calculatePercentage(
                                count.count(),
                                sampleCount
                        )
                ))
                .toList();

        return new DistributionResponse<>(
                filter.from(),
                filter.to(),
                metric,
                sampleCount,
                items
        );
    }

    public RateLimitOverviewResponse getRateLimitOverview(AnalyticsFilter filter) {
        queryValidator.validate(filter);

        AnalyticsQueryRepository.RateLimitCounts counts =
                queryRepository.getRateLimitCounts(filter);

        long notEvaluatedRequests =
                counts.totalRequests()
                        - counts.evaluationAttempts();

        long skippedEvaluations =
                counts.evaluationAttempts()
                        - counts.enforcedEvaluations()
                        - counts.infrastructureFailures();

        double rejectionRate = calculatePercentage(
                counts.rejectedRequests(),
                counts.enforcedEvaluations()
        );

        double allowanceRate = calculatePercentage(
                counts.allowedRequests(),
                counts.enforcedEvaluations()
        );

        double infrastructureFailureRate = calculatePercentage(
                counts.infrastructureFailures(),
                counts.evaluationAttempts()
        );

        return new RateLimitOverviewResponse(
                filter.from(),
                filter.to(),
                counts.totalRequests(),
                counts.evaluationAttempts(),
                notEvaluatedRequests,
                skippedEvaluations,
                counts.enforcedEvaluations(),
                counts.allowedRequests(),
                counts.rejectedRequests(),
                counts.infrastructureFailures(),
                rejectionRate,
                allowanceRate,
                infrastructureFailureRate,
                counts.utilizationSampleCount(),
                counts.minimumObservedUtilizationPercentage(),
                counts.maximumObservedUtilizationPercentage(),
                counts.averageObservedUtilizationPercentage()
        );
    }

    public IdempotencyOverviewResponse getIdempotencyOverview(AnalyticsFilter filter) {
        queryValidator.validate(filter);

        AnalyticsQueryRepository.IdempotencyCounts counts =
                queryRepository.getIdempotencyCounts(filter);

        long unknownConfigurationRequests =
                counts.totalRequests()
                        - counts.enabledRouteRequests()
                        - counts.disabledRouteRequests();

        double replayRate = calculatePercentage(
                counts.replayedRequests(),
                counts.enabledLookupAttempts()
        );

        double overallReplayRate = calculatePercentage(
                counts.replayedRequests(),
                counts.totalRequests()
        );

        double conflictRate = calculatePercentage(
                counts.conflictingRequests(),
                counts.enabledLookupAttempts()
        );

        double inProgressRejectionRate = calculatePercentage(
                counts.inProgressRejections(),
                counts.enabledLookupAttempts()
        );

        return new IdempotencyOverviewResponse(
                filter.from(),
                filter.to(),
                counts.totalRequests(),
                counts.enabledRouteRequests(),
                counts.disabledRouteRequests(),
                unknownConfigurationRequests,
                counts.lookupAttempts(),
                counts.enabledLookupAttempts(),
                counts.disabledLookupAttempts(),
                counts.replayedRequests(),
                counts.conflictingRequests(),
                counts.inProgressRejections(),
                counts.invalidKeyRejections(),
                counts.authenticationRequiredRejections(),
                counts.lookupInfrastructureFailures(),
                counts.completionInfrastructureFailures(),
                counts.completionAttempts(),
                counts.upstreamCallsAvoided(),
                replayRate,
                overallReplayRate,
                conflictRate,
                inProgressRejectionRate
        );
    }

    private double calculateDurationPercentage(
            double duration,
            double totalDuration
    ) {
        if (totalDuration <= 0.0) {
            return 0.0;
        }
        return (duration / totalDuration) * 100.0;
    }

    private StageStatisticsResponse toStageStatistics(
            ProcessingMetric metric,
            AnalyticsQueryRepository.ProcessingStatistics statistics,
            long totalRequests,
            double totalRequestDurationNanos
    ) {
        double executionPercentage = calculatePercentage(
                statistics.sampleCount(),
                totalRequests
        );

        double totalDurationMs =
                statistics.totalDurationNanos()
                        / 1_000_000.0;

        double averageContributionPerRequestMs =
                totalRequests == 0
                        ? 0.0
                        : totalDurationMs / totalRequests;

        double contributionPercentage =
                calculateDurationPercentage(
                        statistics.totalDurationNanos(),
                        totalRequestDurationNanos
                );

        List<Double> percentiles =
                statistics.percentilesNanos();

        return new StageStatisticsResponse(
                metric,
                metric.isDerived(),
                metric.isIndividualStage(),
                statistics.sampleCount(),
                executionPercentage,
                totalDurationMs,
                toMilliseconds(
                        statistics.minimumNanos()
                ),
                toMilliseconds(
                        statistics.maximumNanos()
                ),
                toMilliseconds(
                        statistics.averageNanos()
                ),
                toMilliseconds(
                        statistics.standardDeviationNanos()
                ),
                getPercentileMs(percentiles, 0),
                getPercentileMs(percentiles, 1),
                getPercentileMs(percentiles, 2),
                getPercentileMs(percentiles, 3),
                getPercentileMs(percentiles, 4),
                getPercentileMs(percentiles, 5),
                averageContributionPerRequestMs,
                contributionPercentage
        );
    }

    public ProcessingOverviewResponse getProcessingOverview(AnalyticsFilter filter) {
        queryValidator.validate(filter);

        AnalyticsQueryRepository.ProcessingCounts counts =
                queryRepository.getProcessingCounts(filter);

        double totalRequestDurationNanos =
                counts.statistics()
                        .get(ProcessingMetric.TOTAL)
                        .totalDurationNanos();

        List<StageStatisticsResponse> stages =
                Arrays.stream(ProcessingMetric.values())
                        .map(metric -> toStageStatistics(
                                metric,
                                counts.statistics().get(metric),
                                counts.totalRequests(),
                                totalRequestDurationNanos
                        ))
                        .toList();

        ProcessingMetric largestMeasuredContributor = stages.stream()
                .filter(
                        StageStatisticsResponse::individualStage
                )
                .filter(
                        stage -> stage.sampleCount() > 0
                )
                .max(
                        Comparator.comparingDouble(
                                StageStatisticsResponse::totalDurationMs
                        )
                )
                .map(
                        StageStatisticsResponse::metric
                )
                .orElse(null);

        return new ProcessingOverviewResponse(
                filter.from(),
                filter.to(),
                counts.totalRequests(),
                stages,
                largestMeasuredContributor
        );
    }
}