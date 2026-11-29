package tech.raxit.gatekeeper.analytics.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.raxit.gatekeeper.analytics.dto.request.AnalyticsFilter;
import tech.raxit.gatekeeper.analytics.dto.response.TrafficOverviewResponse;
import tech.raxit.gatekeeper.analytics.model.LatencyMetric;
import tech.raxit.gatekeeper.analytics.service.AnalyticsQueryService;
import tech.raxit.gatekeeper.web.exception.ApiException;
import tech.raxit.gatekeeper.web.exception.GlobalExceptionHandler;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AnalyticsControllerTest {

    private static final String BASE_URL = "/api/v1/analytics";
    private static final Instant FROM = Instant.parse("2026-11-26T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-11-27T00:00:00Z");

    private MockMvc mockMvc;
    private AnalyticsQueryService analyticsQueryService;

    @BeforeEach
    void setUp() {
        analyticsQueryService = mock(AnalyticsQueryService.class);

        AnalyticsController controller =
                new AnalyticsController(analyticsQueryService);

        mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .setControllerAdvice(
                        new GlobalExceptionHandler()
                )
                .build();
    }

    @Test
    void shouldReturnTrafficOverview() throws Exception {
        TrafficOverviewResponse response =
                new TrafficOverviewResponse(
                        FROM,
                        TO,
                        100L,
                        0L,
                        90L,
                        0L,
                        8L,
                        2L,
                        90L,
                        10L,
                        90.0,
                        10.0,
                        100.0 / 86400,
                        100.0 / 1440
                );

        when(analyticsQueryService.getTrafficOverview(
                any(AnalyticsFilter.class)
        )).thenReturn(response);

        mockMvc.perform(
                        get(BASE_URL + "/traffic")
                                .param("from", FROM.toString())
                                .param("to", TO.toString())
                                .param("organizationId", "1")
                                .param("routeDatabaseId", "3")
                                .param("gatewayInstanceId", "gateway-local-01")
                                .param("httpMethod", "GET")
                )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.totalRequests").value(100)
                )
                .andExpect(
                        jsonPath("$.successfulRequests").value(90)
                )
                .andExpect(
                        jsonPath("$.failedRequests").value(10)
                );

        verify(analyticsQueryService).getTrafficOverview(
                new AnalyticsFilter(
                        FROM,
                        TO,
                        1L,
                        3L,
                        "gateway-local-01",
                        "GET"
                )
        );
    }

    @Test
    void shouldUseTotalLatencyByDefault() throws Exception {
        mockMvc.perform(
                get(BASE_URL + "/latency")
                        .param("from", FROM.toString())
                        .param("to", TO.toString())
        ).andExpect(status().isOk());

        verify(analyticsQueryService).getLatencyOverview(
                any(AnalyticsFilter.class),
                eq(LatencyMetric.TOTAL)
        );
    }

    @Test
    void shouldBindUpstreamLatencyMetric() throws Exception {
        mockMvc.perform(
                get(BASE_URL + "/latency")
                        .param("from", FROM.toString())
                        .param("to", TO.toString())
                        .param("metric", "UPSTREAM")
        ).andExpect(status().isOk());

        verify(analyticsQueryService).getLatencyOverview(
                any(AnalyticsFilter.class),
                eq(LatencyMetric.UPSTREAM)
        );
    }

    @Test
    void shouldRejectInvalidLatencyMetric() throws Exception {
        mockMvc.perform(
                        get(BASE_URL + "/latency")
                                .param("from", FROM.toString())
                                .param("to", TO.toString())
                                .param("metric", "INVALID")
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(
                        jsonPath("$.message")
                                .value("Invalid value for parameter: metric")
                );
    }

    @Test
    void shouldRejectInvalidOrganizationIdType() throws Exception {
        mockMvc.perform(
                get(BASE_URL + "/traffic")
                        .param("from", FROM.toString())
                        .param("to", TO.toString())
                        .param("organizationId", "abc")
        ).andExpect(status().isBadRequest());
    }

    @Test
    void shouldHandleInvalidAnalyticsQuery() throws Exception {

        when(analyticsQueryService.getTrafficOverview(
                any(AnalyticsFilter.class)
        )).thenThrow(
                new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid time range"
                )
        );

        mockMvc.perform(
                        get(BASE_URL + "/traffic")
                                .param("from", TO.toString())
                                .param("to", FROM.toString())
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(
                        jsonPath("$.message")
                                .value("Invalid time range")
                );
    }

    @Test
    void shouldMapRemainingAnalyticsEndpoints() throws Exception {
        String[] endpoints = {
                "/distributions/http-status",
                "/distributions/upstream-status",
                "/distributions/gateway-outcome",
                "/distributions/authentication-outcome",
                "/rate-limits",
                "/idempotency",
                "/processing"
        };

        for (String endpoint : endpoints) {
            mockMvc.perform(
                    get(BASE_URL + endpoint)
                            .param("from", FROM.toString())
                            .param("to", TO.toString())
            ).andExpect(status().isOk());
        }

        verify(analyticsQueryService)
                .getHttpStatusDistribution(any());

        verify(analyticsQueryService)
                .getUpstreamStatusDistribution(any());

        verify(analyticsQueryService)
                .getGatewayOutcomeDistribution(any());

        verify(analyticsQueryService)
                .getAuthenticationOutcomeDistribution(any());

        verify(analyticsQueryService)
                .getRateLimitOverview(any());

        verify(analyticsQueryService)
                .getIdempotencyOverview(any());

        verify(analyticsQueryService)
                .getProcessingOverview(any());
    }
}