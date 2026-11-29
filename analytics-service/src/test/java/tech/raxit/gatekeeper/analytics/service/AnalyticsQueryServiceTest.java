package tech.raxit.gatekeeper.analytics.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tech.raxit.gatekeeper.analytics.dto.request.AnalyticsFilter;
import tech.raxit.gatekeeper.analytics.dto.response.*;
import tech.raxit.gatekeeper.analytics.model.DistributionMetric;
import tech.raxit.gatekeeper.analytics.model.LatencyMetric;
import tech.raxit.gatekeeper.analytics.model.ProcessingMetric;
import tech.raxit.gatekeeper.analytics.security.WithMockJwt;
import tech.raxit.gatekeeper.contracts.analytics.AuthenticationOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false"
})
@ActiveProfiles("local")
@WithMockJwt
class AnalyticsQueryServiceTest {

    @Autowired
    private AnalyticsQueryService analyticsQueryService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldGetTrafficOverview() {
        Instant to = Instant.now();
        Instant from = to.minus(
                24,
                ChronoUnit.HOURS
        );

        AnalyticsFilter filter = new AnalyticsFilter(
                from,
                to,
                1L,
                null,
                null,
                null
        );

        TrafficOverviewResponse response =
                analyticsQueryService.getTrafficOverview(
                        filter
                );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(response)
        );

        assertTrue(
                response.totalRequests() >= 0
        );

        assertEquals(
                response.totalRequests(),
                response.informationalResponses()
                        + response.successfulResponses()
                        + response.redirectResponses()
                        + response.clientErrors()
                        + response.serverErrors()
        );

        assertEquals(
                response.failedRequests(),
                response.clientErrors()
                        + response.serverErrors()
        );
    }

    @Test
    void shouldGetTotalLatencyOverview() {
        Instant to = Instant.now();

        Instant from = to.minus(
                24,
                ChronoUnit.HOURS
        );

        AnalyticsFilter filter = new AnalyticsFilter(
                from,
                to,
                1L,
                null,
                null,
                null
        );

        LatencyOverviewResponse response =
                analyticsQueryService.getLatencyOverview(
                        filter
                );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(response)
        );

        assertEquals(
                LatencyMetric.TOTAL,
                response.metric()
        );

        assertTrue(
                response.sampleCount() >= 0
        );

        if (response.sampleCount() > 0) {
            assertNotNull(response.minimumMs());

            assertNotNull(response.maximumMs());

            assertNotNull(response.averageMs());

            assertNotNull(response.standardDeviationMs());

            assertNotNull(response.p50Ms());

            assertNotNull(response.p999Ms());

            assertTrue(
                    response.minimumMs()
                            <= response.averageMs()
            );

            assertTrue(
                    response.averageMs()
                            <= response.maximumMs()
            );

            assertTrue(
                    response.standardDeviationMs() >= 0
            );

            assertTrue(
                    response.p50Ms() <= response.p75Ms()
            );

            assertTrue(
                    response.p75Ms() <= response.p90Ms()
            );

            assertTrue(
                    response.p90Ms() <= response.p95Ms()
            );

            assertTrue(
                    response.p95Ms() <= response.p99Ms()
            );

            assertTrue(
                    response.p99Ms() <= response.p999Ms()
            );
        }
    }

    @Test
    void shouldGetUpstreamLatencyOverview() {
        Instant to = Instant.now();

        AnalyticsFilter filter = new AnalyticsFilter(
                to.minus(24, ChronoUnit.HOURS),
                to,
                1L,
                null,
                null,
                null
        );

        LatencyOverviewResponse total =
                analyticsQueryService.getLatencyOverview(
                        filter,
                        LatencyMetric.TOTAL
                );

        LatencyOverviewResponse upstream =
                analyticsQueryService.getLatencyOverview(
                        filter,
                        LatencyMetric.UPSTREAM
                );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(upstream)
        );

        assertEquals(
                LatencyMetric.UPSTREAM,
                upstream.metric()
        );

        assertTrue(
                upstream.sampleCount()
                        <= total.sampleCount()
        );
    }

    @Test
    void shouldReturnNullLatencyWhenNoSamplesExist() {
        Instant from = Instant.parse(
                "2000-01-01T00:00:00Z"
        );

        Instant to = from.plus(
                1,
                ChronoUnit.HOURS
        );

        AnalyticsFilter filter = new AnalyticsFilter(
                from,
                to,
                null,
                null,
                null,
                null
        );

        LatencyOverviewResponse response =
                analyticsQueryService.getLatencyOverview(
                        filter
                );

        assertEquals(
                0L,
                response.sampleCount()
        );

        assertNull(response.minimumMs());

        assertNull(response.maximumMs());

        assertNull(response.averageMs());

        assertNull(response.standardDeviationMs());

        assertNull(response.p50Ms());

        assertNull(response.p75Ms());

        assertNull(response.p90Ms());

        assertNull(response.p95Ms());

        assertNull(response.p99Ms());

        assertNull(response.p999Ms());
    }

    @Test
    void shouldGetHttpStatusDistribution() {
        Instant to = Instant.now();

        AnalyticsFilter filter = new AnalyticsFilter(
                to.minus(24, ChronoUnit.HOURS),
                to,
                1L,
                null,
                null,
                null
        );

        DistributionResponse<Integer> response =
                analyticsQueryService.getHttpStatusDistribution(
                        filter
                );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(response)
        );

        assertEquals(
                DistributionMetric.HTTP_STATUS,
                response.metric()
        );

        assertValidDistribution(response);

        assertTrue(
                response.items().stream()
                        .allMatch(item ->
                                item.value() >= 100 && item.value() <= 599
                        )
        );
    }

    @Test
    void shouldGetUpstreamStatusDistribution() {
        Instant to = Instant.now();

        AnalyticsFilter filter = new AnalyticsFilter(
                to.minus(24, ChronoUnit.HOURS),
                to,
                1L,
                null,
                null,
                null
        );

        DistributionResponse<Integer> response =
                analyticsQueryService.getUpstreamStatusDistribution(
                        filter
                );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(response)
        );

        assertEquals(
                DistributionMetric.UPSTREAM_STATUS,
                response.metric()
        );

        assertValidDistribution(response);

        assertTrue(
                response.items().stream()
                        .allMatch(item ->
                                item.value() >= 100 && item.value() <= 599
                        )
        );
    }

    @Test
    void shouldGetGatewayOutcomeDistribution() {
        Instant to = Instant.now();

        AnalyticsFilter filter = new AnalyticsFilter(
                to.minus(24, ChronoUnit.HOURS),
                to,
                null,
                null,
                null,
                null
        );

        DistributionResponse<GatewayOutcome> response =
                analyticsQueryService.getGatewayOutcomeDistribution(
                        filter
                );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(response)
        );

        assertEquals(
                DistributionMetric.GATEWAY_OUTCOME,
                response.metric()
        );

        assertValidDistribution(response);
    }

    @Test
    void shouldGetAuthenticationOutcomeDistribution() {
        Instant to = Instant.now();

        AnalyticsFilter filter = new AnalyticsFilter(
                to.minus(24, ChronoUnit.HOURS),
                to,
                null,
                null,
                null,
                null
        );

        DistributionResponse<AuthenticationOutcome> response =
                analyticsQueryService
                        .getAuthenticationOutcomeDistribution(
                                filter
                        );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(response)
        );

        assertEquals(
                DistributionMetric.AUTHENTICATION_OUTCOME,
                response.metric()
        );

        assertValidDistribution(response);
    }

    @Test
    void shouldReturnEmptyDistributionWhenNoEventsExist() {
        Instant from = Instant.parse(
                "2000-01-01T00:00:00Z"
        );

        AnalyticsFilter filter = new AnalyticsFilter(
                from,
                from.plus(1, ChronoUnit.HOURS),
                null,
                null,
                null,
                null
        );

        DistributionResponse<Integer> response =
                analyticsQueryService.getHttpStatusDistribution(
                        filter
                );

        assertEquals(
                0L,
                response.sampleCount()
        );

        assertTrue(
                response.items().isEmpty()
        );
    }

    private void assertValidDistribution(DistributionResponse<?> response) {
        long totalCount = response.items().stream()
                .mapToLong(DistributionItem::count)
                .sum();

        assertEquals(
                response.sampleCount(),
                totalCount
        );

        double totalPercentage = response.items().stream()
                .mapToDouble(DistributionItem::percentage)
                .sum();

        if (response.sampleCount() == 0) {
            assertTrue(response.items().isEmpty());

            assertEquals(
                    0.0,
                    totalPercentage,
                    0.000001
            );

        } else {
            assertEquals(
                    100.0,
                    totalPercentage,
                    0.000001
            );
        }

        for (int i = 0; i < response.items().size(); i++) {

            DistributionItem<?> item = response.items().get(i);

            assertNotNull(item.value());

            assertTrue(item.count() > 0);

            assertTrue(item.percentage() > 0);

            assertTrue(item.percentage() <= 100);

            if (i > 0) {
                assertTrue(
                        response.items().get(i - 1).count() >= item.count()
                );
            }
        }
    }

    @Test
    void shouldGetRateLimitOverview() {
        Instant to = Instant.now();

        AnalyticsFilter filter = new AnalyticsFilter(
                to.minus(24, ChronoUnit.HOURS),
                to,
                1L,
                null,
                null,
                null
        );

        RateLimitOverviewResponse response =
                analyticsQueryService.getRateLimitOverview(
                        filter
                );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(response)
        );

        assertEquals(
                response.totalRequests(),
                response.evaluationAttempts()
                        + response.notEvaluatedRequests()
        );

        assertEquals(
                response.evaluationAttempts(),
                response.enforcedEvaluations()
                        + response.skippedEvaluations()
                        + response.infrastructureFailures()
        );

        assertEquals(
                response.enforcedEvaluations(),
                response.allowedRequests() + response.rejectedRequests()
        );

        assertTrue(
                response.skippedEvaluations() >= 0
        );

        assertTrue(
                response.utilizationSampleCount()
                        <= response.enforcedEvaluations()
        );

        assertValidPercentage(
                response.rejectionRate()
        );

        assertValidPercentage(
                response.allowanceRate()
        );

        assertValidPercentage(
                response.infrastructureFailureRate()
        );

        if (response.utilizationSampleCount() > 0) {
            assertNotNull(
                    response.minimumObservedUtilizationPercentage()
            );

            assertNotNull(
                    response.maximumObservedUtilizationPercentage()
            );

            assertNotNull(
                    response.averageObservedUtilizationPercentage()
            );

            assertValidPercentage(
                    response.minimumObservedUtilizationPercentage()
            );

            assertValidPercentage(
                    response.maximumObservedUtilizationPercentage()
            );

            assertValidPercentage(
                    response.averageObservedUtilizationPercentage()
            );

            assertTrue(
                    response.minimumObservedUtilizationPercentage()
                            <= response.averageObservedUtilizationPercentage()
                            + 0.000001
            );

            assertTrue(
                    response.averageObservedUtilizationPercentage()
                            <= response.maximumObservedUtilizationPercentage()
                            + 0.000001
            );
        }
    }

    @Test
    void shouldGetIdempotencyOverview() {
        Instant to = Instant.now();

        AnalyticsFilter filter = new AnalyticsFilter(
                to.minus(24, ChronoUnit.HOURS),
                to,
                1L,
                null,
                null,
                null
        );

        IdempotencyOverviewResponse response =
                analyticsQueryService.getIdempotencyOverview(
                        filter
                );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(response)
        );

        assertEquals(
                response.totalRequests(),
                response.enabledRouteRequests()
                        + response.disabledRouteRequests()
                        + response.unknownConfigurationRequests()
        );

        assertTrue(
                response.enabledLookupAttempts()
                        <= response.enabledRouteRequests()
        );

        assertTrue(
                response.enabledLookupAttempts()
                        + response.disabledLookupAttempts()
                        <= response.lookupAttempts()
        );

        assertTrue(
                response.replayedRequests()
                        <= response.enabledLookupAttempts()
        );

        assertEquals(
                response.replayedRequests(),
                response.upstreamCallsAvoided()
        );

        assertValidPercentage(
                response.replayRate()
        );

        assertValidPercentage(
                response.overallReplayRate()
        );

        assertValidPercentage(
                response.conflictRate()
        );

        assertValidPercentage(
                response.inProgressRejectionRate()
        );
    }

    @Test
    void shouldReturnEmptyPolicyAnalytics() {
        Instant from = Instant.parse(
                "2000-01-01T00:00:00Z"
        );

        AnalyticsFilter filter = new AnalyticsFilter(
                from,
                from.plus(1, ChronoUnit.HOURS),
                null,
                null,
                null,
                null
        );


        RateLimitOverviewResponse rateLimit =
                analyticsQueryService.getRateLimitOverview(
                        filter
                );

        IdempotencyOverviewResponse idempotency =
                analyticsQueryService.getIdempotencyOverview(
                        filter
                );

        assertEquals(
                0L,
                rateLimit.totalRequests()
        );

        assertEquals(
                0L,
                rateLimit.evaluationAttempts()
        );

        assertEquals(
                0L,
                rateLimit.utilizationSampleCount()
        );

        assertNull(
                rateLimit.minimumObservedUtilizationPercentage()
        );

        assertNull(
                rateLimit.maximumObservedUtilizationPercentage()
        );

        assertNull(
                rateLimit.averageObservedUtilizationPercentage()
        );

        assertEquals(
                0L,
                idempotency.totalRequests()
        );

        assertEquals(
                0L,
                idempotency.replayedRequests()
        );

        assertEquals(
                0.0,
                idempotency.replayRate()
        );
    }

    private void assertValidPercentage(double percentage) {
        assertTrue(
                Double.isFinite(percentage)
        );

        assertTrue(
                percentage >= 0.0
        );

        assertTrue(
                percentage <= 100.0 + 0.000001
        );
    }

    @Test
    void shouldGetProcessingOverview() {
        Instant to = Instant.now();

        AnalyticsFilter filter = new AnalyticsFilter(
                to.minus(24, ChronoUnit.HOURS),
                to,
                1L,
                null,
                null,
                null
        );

        ProcessingOverviewResponse response =
                analyticsQueryService.getProcessingOverview(
                        filter
                );

        System.out.println(
                objectMapper.writerWithDefaultPrettyPrinter()
                        .writeValueAsString(response)
        );

        assertEquals(
                ProcessingMetric.values().length,
                response.stages().size()
        );

        for (StageStatisticsResponse stage : response.stages()) {

            assertTrue(
                    stage.sampleCount() >= 0
            );

            assertTrue(
                    stage.sampleCount() <= response.totalRequests()
            );

            assertValidPercentage(
                    stage.executionPercentage()
            );

            assertTrue(
                    stage.totalDurationMs() >= 0
            );

            if (stage.sampleCount() == 0) {
                assertNull(stage.minimumMs());

                assertNull(stage.maximumMs());

                assertNull(stage.averageMs());

                assertNull(stage.p99Ms());

            } else {
                assertNotNull(stage.minimumMs());

                assertNotNull(stage.maximumMs());

                assertNotNull(stage.averageMs());

                assertNotNull(stage.p99Ms());

                assertTrue(
                        stage.minimumMs()
                                <= stage.averageMs() + 0.000001
                );

                assertTrue(
                        stage.averageMs()
                                <= stage.maximumMs() + 0.000001
                );
            }
        }
    }

    private StageStatisticsResponse findStage(
            ProcessingOverviewResponse response,
            ProcessingMetric metric
    ) {
        return response.stages().stream()
                .filter(stage -> stage.metric() == metric)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void shouldCalculateDerivedProcessingDurations() {
        Instant to = Instant.now();

        AnalyticsFilter filter = new AnalyticsFilter(
                to.minus(24, ChronoUnit.HOURS),
                to,
                1L,
                null,
                null,
                null
        );

        ProcessingOverviewResponse response =
                analyticsQueryService.getProcessingOverview(
                        filter
                );

        StageStatisticsResponse total = findStage(
                response,
                ProcessingMetric.TOTAL
        );

        StageStatisticsResponse gateway = findStage(
                response,
                ProcessingMetric.GATEWAY
        );

        StageStatisticsResponse exclusive = findStage(
                response,
                ProcessingMetric.EXCLUSIVE_GATEWAY
        );

        StageStatisticsResponse nonUpstream = findStage(
                response,
                ProcessingMetric.NON_UPSTREAM
        );

        StageStatisticsResponse unaccounted = findStage(
                response,
                ProcessingMetric.UNACCOUNTED_GATEWAY
        );

        assertTrue(
                exclusive.sampleCount()
                        <= gateway.sampleCount()
        );

        assertTrue(
                nonUpstream.sampleCount()
                        <= total.sampleCount()
        );

        assertTrue(
                exclusive.totalDurationMs()
                        <= gateway.totalDurationMs() + 0.000001
        );

        assertTrue(
                nonUpstream.totalDurationMs()
                        <= total.totalDurationMs() + 0.000001
        );

        assertTrue(
                unaccounted.totalDurationMs()
                        <= gateway.totalDurationMs() + 0.000001
        );
    }

    @Test
    void shouldReturnEmptyProcessingOverview() {
        Instant from = Instant.parse(
                "2000-01-01T00:00:00Z"
        );

        AnalyticsFilter filter = new AnalyticsFilter(
                from,
                from.plus(1, ChronoUnit.HOURS),
                null,
                null,
                null,
                null
        );

        ProcessingOverviewResponse response =
                analyticsQueryService.getProcessingOverview(
                        filter
                );

        assertEquals(
                0L,
                response.totalRequests()
        );

        assertEquals(
                ProcessingMetric.values().length,
                response.stages().size()
        );

        assertNull(
                response.largestMeasuredContributor()
        );

        for (StageStatisticsResponse stage : response.stages()) {
            assertEquals(
                    0L,
                    stage.sampleCount()
            );

            assertEquals(
                    0.0,
                    stage.executionPercentage()
            );

            assertEquals(
                    0.0,
                    stage.totalDurationMs()
            );

            assertNull(stage.minimumMs());

            assertNull(stage.maximumMs());

            assertNull(stage.averageMs());

            assertNull(stage.p99Ms());
        }
    }
}