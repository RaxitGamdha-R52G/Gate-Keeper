package tech.raxit.gatekeeper.gateway.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import tech.raxit.gatekeeper.gateway.client.TargetApiClient;
import tech.raxit.gatekeeper.security.identity.CurrentIdentity;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GatewayServiceTest {

    @Mock
    private RouteRegistry routeRegistry;

    @Mock
    private RateLimitService rateLimitService;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private HeaderRuleService headerRuleService;

    @Mock
    private TargetUrlResolver targetUrlResolver;

    @Mock
    private TargetApiClient targetApiClient;

    @Mock
    private CurrentIdentity currentIdentity;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private GatewayService gatewayService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(
                gatewayService,
                "gatewayInstanceId",
                "gateway-test-01"
        );
    }

    private void mockSerialization() {
        ObjectMapper realMapper = JsonMapper.builder().build();

        when(objectMapper.writeValueAsBytes(any()))
                .thenAnswer(invocation ->
                        realMapper.writeValueAsBytes(
                                invocation.getArgument(0)
                        )
                );
    }

    @Test
    void shouldResolveRouteUsingAuthenticatedOrganizationId() {
        mockSerialization();

        when(currentIdentity.getRequiredOrganizationId())
                .thenReturn(1L);

        when(routeRegistry.find(1L, "/orders"))
                .thenReturn(Optional.empty());

        var request = new MockHttpServletRequest(
                "GET",
                "/orders"
        );

        var response = gatewayService.handle(request);

        assertEquals(
                HttpStatus.NOT_FOUND,
                response.getStatusCode()
        );

        verify(currentIdentity).getRequiredOrganizationId();

        verify(routeRegistry).find(1L, "/orders");

        verifyNoInteractions(targetApiClient);
    }

    @Test
    void shouldIgnoreClientSuppliedOrganizationId() {
        mockSerialization();

        when(currentIdentity.getRequiredOrganizationId())
                .thenReturn(1L);

        when(routeRegistry.find(1L, "/orders"))
                .thenReturn(Optional.empty());

        var request = new MockHttpServletRequest(
                "GET",
                "/orders"
        );

        request.addHeader("X-Organization-ID", "2");
        request.addParameter("organizationId", "2");

        var response = gatewayService.handle(request);

        assertEquals(
                HttpStatus.NOT_FOUND,
                response.getStatusCode()
        );

        verify(routeRegistry).find(1L, "/orders");

        verifyNoMoreInteractions(routeRegistry);

        verifyNoInteractions(targetApiClient);
    }

    @Test
    void shouldNotExecutePoliciesWhenRouteIsMissing() {
        mockSerialization();

        when(currentIdentity.getRequiredOrganizationId())
                .thenReturn(1L);

        when(routeRegistry.find(1L, "/orders"))
                .thenReturn(Optional.empty());

        var request = new MockHttpServletRequest(
                "GET",
                "/orders"
        );

        var response = gatewayService.handle(request);

        assertEquals(
                HttpStatus.NOT_FOUND,
                response.getStatusCode()
        );

        verifyNoInteractions(
                rateLimitService,
                idempotencyService,
                headerRuleService,
                targetUrlResolver,
                targetApiClient
        );
    }

    @Test
    void shouldRejectInvalidOrganizationIdentity() {
        when(currentIdentity.getRequiredOrganizationId())
                .thenThrow(
                        new AccessDeniedException(
                                "Invalid organization identity"
                        )
                );

        var request = new MockHttpServletRequest(
                "GET",
                "/orders"
        );

        assertThrows(
                AccessDeniedException.class,
                () -> gatewayService.handle(request)
        );

        verifyNoInteractions(
                routeRegistry,
                rateLimitService,
                idempotencyService,
                headerRuleService,
                targetUrlResolver,
                targetApiClient
        );
    }
}