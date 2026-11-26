package tech.raxit.gatekeeper.gateway.model;

import org.springframework.http.ResponseEntity;

public record IdempotencyResult(
        String redisKey,
        String reservation,
        String fingerprint,
        ResponseEntity<byte[]> cachedResponse
) {

    public boolean isReplay() {
        return cachedResponse != null;
    }
}