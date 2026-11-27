package tech.raxit.gatekeeper.analytics.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum DistributionMetric {

    HTTP_STATUS("statusCode"),

    UPSTREAM_STATUS("upstreamStatusCode"),

    GATEWAY_OUTCOME("outcome"),

    AUTHENTICATION_OUTCOME("authenticationOutcome");

    private final String fieldPath;
}