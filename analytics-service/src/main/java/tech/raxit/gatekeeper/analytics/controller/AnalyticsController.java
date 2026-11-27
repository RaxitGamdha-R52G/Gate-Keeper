package tech.raxit.gatekeeper.analytics.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;
import tech.raxit.gatekeeper.analytics.dto.request.AnalyticsFilter;
import tech.raxit.gatekeeper.analytics.dto.response.*;
import tech.raxit.gatekeeper.analytics.model.LatencyMetric;
import tech.raxit.gatekeeper.analytics.service.AnalyticsQueryService;
import tech.raxit.gatekeeper.contracts.analytics.AuthenticationOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;

@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@ConditionalOnProperty(
        prefix = "gatekeeper.analytics.api",
        name = "enabled",
        havingValue = "true"
)
public class AnalyticsController {

    private final AnalyticsQueryService analyticsQueryService;

    @GetMapping("/traffic")
    public TrafficOverviewResponse getTrafficOverview(
            @ModelAttribute AnalyticsFilter filter
    ) {
        return analyticsQueryService.getTrafficOverview(filter);
    }

    @GetMapping("/latency")
    public LatencyOverviewResponse getLatencyOverview(
            @ModelAttribute AnalyticsFilter filter,
            @RequestParam(defaultValue = "TOTAL") LatencyMetric metric
    ) {
        return analyticsQueryService.getLatencyOverview(
                filter,
                metric
        );
    }

    @GetMapping("/distributions/http-status")
    public DistributionResponse<Integer> getHttpStatusDistribution(
            @ModelAttribute AnalyticsFilter filter
    ) {
        return analyticsQueryService.getHttpStatusDistribution(filter);
    }

    @GetMapping("/distributions/upstream-status")
    public DistributionResponse<Integer> getUpstreamStatusDistribution(
            @ModelAttribute AnalyticsFilter filter
    ) {
        return analyticsQueryService.getUpstreamStatusDistribution(filter);
    }

    @GetMapping("/distributions/gateway-outcome")
    public DistributionResponse<GatewayOutcome> getGatewayOutcomeDistribution(
            @ModelAttribute AnalyticsFilter filter
    ) {
        return analyticsQueryService.getGatewayOutcomeDistribution(filter);
    }

    @GetMapping("/distributions/authentication-outcome")
    public DistributionResponse<AuthenticationOutcome> getAuthenticationOutcomeDistribution(
            @ModelAttribute AnalyticsFilter filter
    ) {
        return analyticsQueryService.getAuthenticationOutcomeDistribution(filter);
    }

    @GetMapping("/rate-limits")
    public RateLimitOverviewResponse getRateLimitOverview(
            @ModelAttribute AnalyticsFilter filter
    ) {
        return analyticsQueryService.getRateLimitOverview(filter);
    }

    @GetMapping("/idempotency")
    public IdempotencyOverviewResponse getIdempotencyOverview(
            @ModelAttribute AnalyticsFilter filter
    ) {
        return analyticsQueryService.getIdempotencyOverview(filter);
    }

    @GetMapping("/processing")
    public ProcessingOverviewResponse getProcessingOverview(
            @ModelAttribute AnalyticsFilter filter
    ) {
        return analyticsQueryService.getProcessingOverview(filter);
    }
}