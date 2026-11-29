package tech.raxit.gatekeeper.gateway.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.pattern.PathPatternParser;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RouteRegistryTest {

    private RouteRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new RouteRegistry(new PathPatternParser());
    }

    private GatewayRoute route(
            Long organizationId,
            String routeId,
            String pathPattern
    ) {
        GatewayRoute route = new GatewayRoute();

        route.setOrganizationId(organizationId);
        route.setRouteId(routeId);
        route.setPathPattern(pathPattern);
        route.setActive(true);
        route.setAllowedMethods(Set.of("GET", "POST"));
        route.setTargetPathPrefix(
                "http://localhost:8093/orders"
        );

        return route;
    }

    @Test
    void shouldFindRouteForOwnOrganization() {
        registry.replaceAll(List.of(
                route(1L, "route-1", "/orders/**")
        ));

        var result = registry.find(1L, "/orders/101")
                .orElseThrow();

        assertEquals(
                "route-1",
                result.getGatewayRoute().getRouteId()
        );
    }

    @Test
    void shouldNotFindAnotherOrganizationsRoute() {
        registry.replaceAll(List.of(
                route(2L, "route-2", "/orders/**")
        ));

        assertTrue(
                registry.find(1L, "/orders/101").isEmpty()
        );
    }

    @Test
    void shouldSupportSamePathForDifferentOrganizations() {
        registry.replaceAll(List.of(
                route(1L, "route-1", "/orders/**"),
                route(2L, "route-2", "/orders/**")
        ));

        var first = registry.find(1L, "/orders/101")
                .orElseThrow();

        var second = registry.find(2L, "/orders/101")
                .orElseThrow();

        assertEquals(
                "route-1",
                first.getGatewayRoute().getRouteId()
        );

        assertEquals(
                "route-2",
                second.getGatewayRoute().getRouteId()
        );
    }

    @Test
    void shouldSelectMostSpecificRouteWithinOrganization() {
        registry.replaceAll(List.of(
                route(1L, "general", "/orders/**"),
                route(1L, "specific", "/orders/latest")
        ));

        var result = registry.find(1L, "/orders/latest")
                .orElseThrow();

        assertEquals(
                "specific",
                result.getGatewayRoute().getRouteId()
        );
    }

    @Test
    void shouldIgnoreMoreSpecificRouteFromAnotherOrganization() {
        registry.replaceAll(List.of(
                route(1L, "own-route", "/orders/**"),
                route(2L, "other-route", "/orders/latest")
        ));

        var result = registry.find(1L, "/orders/latest")
                .orElseThrow();

        assertEquals(
                "own-route",
                result.getGatewayRoute().getRouteId()
        );
    }

    @Test
    void shouldIgnoreInactiveRoutes() {
        GatewayRoute inactive =
                route(1L, "inactive", "/orders/**");

        inactive.setActive(false);

        registry.replaceAll(List.of(inactive));

        assertTrue(
                registry.find(1L, "/orders/101").isEmpty()
        );
    }

    @Test
    void shouldReturnEmptyWhenNoPathMatches() {
        registry.replaceAll(List.of(
                route(1L, "route-1", "/orders/**")
        ));

        assertTrue(
                registry.find(1L, "/products/101").isEmpty()
        );
    }

    @Test
    void shouldRejectNullOrganizationId() {
        assertThrows(
                NullPointerException.class,
                () -> registry.find(null, "/orders")
        );
    }

    @Test
    void shouldKeepPreviousRoutesWhenRefreshFails() {
        registry.replaceAll(List.of(
                route(1L, "valid", "/orders/**")
        ));

        GatewayRoute invalid =
                route(1L, "invalid", "/orders/{id}");

        assertThrows(
                IllegalArgumentException.class,
                () -> registry.replaceAll(List.of(invalid))
        );

        assertTrue(
                registry.find(1L, "/orders/101").isPresent()
        );
    }
}