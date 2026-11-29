package tech.raxit.gatekeeper.gateway.service;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;
import tech.raxit.gatekeeper.gateway.dto.HeaderRule;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

@Service
public class HeaderRuleService {

    private static final Set<String> EXCLUDED_HEADERS = Set.of(
            "connection",
            "keep-alive",
            "proxy-authenticate",
            "proxy-authorization",
            "proxy-connection",
            "te",
            "trailer",
            "transfer-encoding",
            "upgrade",
            "host",
            "content-length",
            "expect"
    );

    public HttpHeaders requestHeaders(
            HttpServletRequest request,
            GatewayRoute route,
            String correlationId
    ) {
        HttpHeaders headers = new HttpHeaders();

        Collections.list(request.getHeaderNames())
                .forEach(name ->
                        Collections.list(request.getHeaders(name))
                                .forEach(value ->
                                        headers.add(name, value)
                                )
                );

        removeExcludedHeaders(headers);

        headers.remove(HttpHeaders.AUTHORIZATION);

        // Do not trust client-supplied forwarding headers.
        headers.remove("Forwarded");
        headers.remove("X-Forwarded-For");
        headers.remove("X-Forwarded-Host");
        headers.remove("X-Forwarded-Proto");
        headers.remove("X-Forwarded-Port");
        headers.remove("X-Forwarded-Prefix");
        headers.remove("X-Real-IP");

        applyRules(headers, route, "REQUEST");

        removeExcludedHeaders(headers);

        headers.set("X-Correlation-ID", correlationId);
        headers.set("X-Forwarded-For", request.getRemoteAddr());
        headers.set("X-Forwarded-Proto", request.getScheme());

        return headers;
    }

    public HttpHeaders responseHeaders(
            HttpHeaders targetHeaders,
            GatewayRoute route
    ) {
        HttpHeaders headers = new HttpHeaders();

        targetHeaders.forEach((name, values) ->
                values.forEach(value -> headers.add(name, value))
        );

        removeExcludedHeaders(headers);

        applyRules(headers, route, "RESPONSE");

        removeExcludedHeaders(headers);

        return headers;
    }

    private void applyRules(
            HttpHeaders headers,
            GatewayRoute route,
            String direction
    ) {
        if (route.getHeaderRules() == null) {
            return;
        }

        for (HeaderRule rule : route.getHeaderRules()) {

            if (!direction.equalsIgnoreCase(rule.getDirection())) {
                continue;
            }

            String name = rule.getHeaderName();
            String value = rule.getHeaderValue();

            switch (rule.getAction().toUpperCase(Locale.ROOT)) {
                case "ADD" -> headers.add(name, value);
                case "SET" -> headers.set(name, value);
                case "REMOVE" -> headers.remove(name);

                default -> throw new IllegalArgumentException(
                        "Unsupported header action: "
                                + rule.getAction()
                );
            }
        }
    }

    private void removeExcludedHeaders(HttpHeaders headers) {
        Set<String> excluded = new HashSet<>(EXCLUDED_HEADERS);

        // Connection can declare additional hop-by-hop headers.
        var connectionValues = headers.get(HttpHeaders.CONNECTION);

        if (connectionValues != null) {
            for (String value : connectionValues) {
                for (String name : value.split(",")) {
                    excluded.add(
                            name.trim().toLowerCase(Locale.ROOT)
                    );
                }
            }
        }

        excluded.forEach(headers::remove);
    }
}