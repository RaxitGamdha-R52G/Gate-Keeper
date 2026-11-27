package tech.raxit.gatekeeper.gateway.util;

import jakarta.servlet.http.HttpServletRequest;

import java.util.UUID;
import java.util.regex.Pattern;

public final class CorrelationIdUtils {

    public static final String HEADER_NAME = "X-Correlation-ID";

    private static final Pattern VALID_PATTERN =
            Pattern.compile("[A-Za-z0-9._-]{1,128}");

    private CorrelationIdUtils() {
    }

    public static String resolve(HttpServletRequest request) {

        String correlationId = request.getHeader(HEADER_NAME);

        if (correlationId != null && VALID_PATTERN.matcher(correlationId).matches()) {
            return correlationId;
        }

        return UUID.randomUUID().toString();
    }
}