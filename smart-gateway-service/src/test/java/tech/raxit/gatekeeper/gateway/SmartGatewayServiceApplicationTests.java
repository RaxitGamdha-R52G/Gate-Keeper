package tech.raxit.gatekeeper.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.util.pattern.PathPatternParser;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;
import tech.raxit.gatekeeper.gateway.service.RouteRegistry;
import tech.raxit.gatekeeper.gateway.service.TargetUrlResolver;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SmartGatewayServiceApplicationTests {
    private GatewayRoute route() {
        GatewayRoute route = new GatewayRoute();

        route.setActive(true);
        route.setOrganizationId(1L);
        route.setPathPattern("/test-org/orders/**");
        route.setAllowedMethods(Set.of("GET", "POST"));
        route.setTargetPathPrefix("http://localhost:8093/orders");

        return route;
    }

    @Test
    void forwardsLegacyUrlAndQuery() {
        RouteRegistry registry = new RouteRegistry(new PathPatternParser());

        registry.replaceAll(List.of(route()));

        var request = new MockHttpServletRequest("GET", "/test-org/orders/101");

        request.setQueryString("status=NEW%20ORDER");

        assertEquals("http://localhost:8093/orders/101?status=NEW%20ORDER",
                new TargetUrlResolver().resolve(
                        registry.find(1L, request.getRequestURI())
                                .orElseThrow(),
                        request
                ).toString());
    }

    @Test
    void supportsSplitUrlAndRootMatch() {
        var route = route();

        route.setTargetBaseUrl("http://localhost:8093");
        route.setTargetPathPrefix("/orders");

        var registry = new RouteRegistry(new PathPatternParser());
        registry.replaceAll(List.of(route));

        var request = new MockHttpServletRequest("GET", "/test-org/orders");

        assertEquals("http://localhost:8093/orders",
                new TargetUrlResolver().resolve(
                        registry.find(1L, request.getRequestURI())
                                .orElseThrow(),
                        request
                ).toString());

        assertTrue(registry.find(1L, "/test-org/orders-other").isEmpty());
    }

    @Test
    void invalidRefreshKeepsPreviousRoutes() {
        var registry = new RouteRegistry(new PathPatternParser());
        registry.replaceAll(List.of(route()));

        var invalid = route();
        invalid.setPathPattern("/orders/{id}");

        assertThrows(
                IllegalArgumentException.class,
                () -> registry.replaceAll(List.of(invalid))
        );

        assertTrue(registry.find(1L, "/test-org/orders").isPresent());
    }

    @Test
    void shouldNotMatchRouteFromAnotherOrganization() {
        var registry = new RouteRegistry(new PathPatternParser());
        registry.replaceAll(List.of(route()));

        assertTrue(
                registry.find(1L, "/test-org/orders").isPresent()
        );

        assertTrue(
                registry.find(2L, "/test-org/orders").isEmpty()
        );
    }

    @Test
    void shouldFindBestMatchWithinOrganization() {
        var general = route();

        var specific = route();
        specific.setPathPattern("/test-org/orders/special/**");

        var anotherOrganization = route();
        anotherOrganization.setOrganizationId(2L);
        anotherOrganization.setPathPattern(
                "/test-org/orders/special/123"
        );

        var registry = new RouteRegistry(new PathPatternParser());
        registry.replaceAll(List.of(
                general,
                specific,
                anotherOrganization
        ));

        var matched = registry.find(
                1L,
                "/test-org/orders/special/123"
        ).orElseThrow();

        assertSame(specific, matched.getGatewayRoute());
    }
}
