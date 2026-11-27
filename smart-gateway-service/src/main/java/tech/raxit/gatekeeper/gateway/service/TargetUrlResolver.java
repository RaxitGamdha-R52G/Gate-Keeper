package tech.raxit.gatekeeper.gateway.service;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;
import tech.raxit.gatekeeper.gateway.model.CompiledRoute;

import java.net.URI;

@Service
public class TargetUrlResolver {
    public static URI target(GatewayRoute route) {
        String base = route.getTargetBaseUrl();
        String prefix = route.getTargetPathPrefix();
        String value;
        if (base == null || base.isBlank()) {
            value = prefix;
        } else {
            URI origin = URI.create(base);
            validate(origin);
            if (prefix != null && !prefix.isEmpty() && (!prefix.startsWith("/") || prefix.startsWith("//"))) {
                throw new IllegalArgumentException("Target prefix must be an absolute path");
            }
            value = trimSlash(base) + (prefix == null ? "" : prefix);
        }
        if (value == null) throw new IllegalArgumentException("Missing target URL");
        URI uri = URI.create(value);
        validate(uri);
        return uri;
    }

    private static void validate(URI uri) {
        if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Invalid HTTP target URL");
        }
    }

    public URI resolve(CompiledRoute compiled, HttpServletRequest request) {
        String path = request.getRequestURI();
        String prefix = compiled.getSourcePathPrefix();
        if (!path.startsWith(prefix)) throw new IllegalArgumentException("Path prefix mismatch");
        String suffix = path.substring(prefix.length());
        String value = target(compiled.getGatewayRoute()).toASCIIString();
        if (!suffix.isEmpty()) value = trimSlash(value) + (suffix.startsWith("/") ? suffix : "/" + suffix);
        if (request.getQueryString() != null) value += "?" + request.getQueryString();
        return URI.create(value);
    }

    private static String trimSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
