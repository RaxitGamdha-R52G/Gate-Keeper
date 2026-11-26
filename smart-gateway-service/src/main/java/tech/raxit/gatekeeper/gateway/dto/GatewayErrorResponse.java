package tech.raxit.gatekeeper.gateway.dto;

import java.time.LocalDateTime;

public record GatewayErrorResponse(
        int status,
        String message,
        String correlationId,
        LocalDateTime timestamp
) {
}
