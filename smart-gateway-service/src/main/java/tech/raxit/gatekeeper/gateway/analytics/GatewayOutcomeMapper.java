package tech.raxit.gatekeeper.gateway.analytics;

import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;

public final class GatewayOutcomeMapper {

    private GatewayOutcomeMapper() {
    }

    public static GatewayOutcome from(String outcome) {
        if (outcome == null) {
            return GatewayOutcome.UNKNOWN;
        }

        if ("POLICY_UNAVAILABLE".equals(outcome)) {
            return GatewayOutcome.RATE_LIMIT_UNAVAILABLE;
        }

        try {
            return GatewayOutcome.valueOf(outcome);

        } catch (IllegalArgumentException exception) {
            return GatewayOutcome.UNKNOWN;
        }
    }
}