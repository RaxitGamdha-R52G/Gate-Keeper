package tech.raxit.gatekeeper.gateway.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import tech.raxit.gatekeeper.gateway.client.ManagementApiClient;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayConfigurationLoader implements ApplicationRunner {
    private final ManagementApiClient managementApiClient;
    private final RouteRegistry routeRegistry;

    @Override
    public void run(@NonNull ApplicationArguments args) throws Exception {
        refresh();
    }

    public synchronized void refresh() {
        List<GatewayRoute> routes = managementApiClient.fetchActiveRoutes();

        if (routes == null) throw new IllegalStateException("Management API returned no route list");
        routeRegistry.replaceAll(routes);
        routes.stream().filter(GatewayRoute::isActive).forEach(route -> {
            log.info(
                    "Route loaded: id={}, pathPattern={}, target={}, active={}",
                    route.getRouteId(),
                    route.getPathPattern(),
                    TargetUrlResolver.target(route),
                    route.isActive()
            );
        });

    }
}
