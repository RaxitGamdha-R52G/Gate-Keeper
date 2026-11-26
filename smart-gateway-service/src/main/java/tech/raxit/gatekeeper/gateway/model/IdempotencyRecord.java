package tech.raxit.gatekeeper.gateway.model;

import java.util.List;
import java.util.Map;

public record IdempotencyRecord(
        String state,
        String owner,
        String fingerprint,
        Integer statusCode,
        Map<String, List<String>> headers,
        byte[] body
) {
}