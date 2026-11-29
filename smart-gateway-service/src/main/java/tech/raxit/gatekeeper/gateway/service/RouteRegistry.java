package tech.raxit.gatekeeper.gateway.service;

import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Service;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;
import tech.raxit.gatekeeper.gateway.model.CompiledRoute;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class RouteRegistry {
    private final AtomicReference<List<CompiledRoute>> routes;
    private final PathPatternParser pathPatternParser;

    public RouteRegistry(PathPatternParser pathPatternParser) {
        routes = new AtomicReference<>(Collections.emptyList());
        this.pathPatternParser = pathPatternParser;
    }

    public void replaceAll(List<GatewayRoute> gatewayRoutes) {

        List<CompiledRoute> compiledRoutes =
                gatewayRoutes == null
                        ? List.of()
                        : gatewayRoutes.stream()
                        .filter(GatewayRoute::isActive)
                        .map(route -> {
                            validate(route);
                            PathPattern pattern =
                                    pathPatternParser.parse(route.getPathPattern());

                            return new CompiledRoute(
                                    route,
                                    pattern,
                                    sourcePrefix(route.getPathPattern())
                            );
                        })
                        .sorted((first, second) ->
                                PathPattern.SPECIFICITY_COMPARATOR.compare(
                                        first.getPathPattern(),
                                        second.getPathPattern()
                                )
                        )
                        .toList();

        routes.set(compiledRoutes);
    }

    public Optional<CompiledRoute> find(
            Long organizationId,
            String requestPath
    ) {
        Objects.requireNonNull(organizationId, "Organization ID is required");

        PathContainer path = PathContainer.parsePath(requestPath);

        return routes.get()
                .stream()
                .filter(route -> Objects.equals(
                        route.getGatewayRoute().getOrganizationId(),
                        organizationId
                ))
                .filter(route -> route.getPathPattern().matches(path))
                .findFirst();
    }

    private void validate(GatewayRoute route) {
        String pattern = route.getPathPattern();
        if (pattern == null || !pattern.startsWith("/") || sourcePrefix(pattern).matches(".*[\\*?{}%].*")) {
            throw new IllegalArgumentException("Only literal paths and trailing /** are supported");
        }
        if (route.getAllowedMethods() == null || route.getAllowedMethods().isEmpty())
            throw new IllegalArgumentException("Route requires allowed methods");
        if (route.getResponseTimeoutMs() != null && route.getResponseTimeoutMs() <= 0)
            throw new IllegalArgumentException("Timeout must be positive");
        if (route.getRequestsPerMinute() != null && route.getRequestsPerMinute() <= 0)
            throw new IllegalArgumentException("Rate limit must be positive or null");
        TargetUrlResolver.target(route);
    }

    private String sourcePrefix(String pathPattern) {
        if (pathPattern.endsWith("/**")) {
            return pathPattern.substring(0, pathPattern.length() - 3);
        }

        return pathPattern;
    }
}
