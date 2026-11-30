package tech.raxit.gatekeeper.gateway.security;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tech.raxit.gatekeeper.contracts.analytics.AuthenticationOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayAnalyticsEvent;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;
import tech.raxit.gatekeeper.contracts.security.GatekeeperRoles;
import tech.raxit.gatekeeper.contracts.security.JwtAudiences;
import tech.raxit.gatekeeper.contracts.security.JwtClaimNames;
import tech.raxit.gatekeeper.gateway.analytics.GatewayAnalyticsPublisher;
import tech.raxit.gatekeeper.gateway.analytics.GatewaySecurityInstrumentation;
import tech.raxit.gatekeeper.gateway.config.SecurityConfig;
import tech.raxit.gatekeeper.gateway.controller.GatewayController;
import tech.raxit.gatekeeper.gateway.filter.GatewayAnalyticsFilter;
import tech.raxit.gatekeeper.gateway.service.GatewayService;
import tech.raxit.gatekeeper.security.autoconfigure.JwtAutoConfiguration;
import tech.raxit.gatekeeper.security.autoconfigure.ServletSecurityAutoConfiguration;
import tech.raxit.gatekeeper.web.autoconfigure.WebAutoConfiguration;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = GatewayController.class,
        properties = {
                "security.jwt.enabled=true",
                "security.jwt.public-key=classpath:unused.pem",
                "security.jwt.issuer=gatekeeper-api-management",
                "security.jwt.audience=gatekeeper-gateway",
                "security.jwt.clock-skew=30s",
                "security.jwt.max-token-lifetime=1h"
        }
)
@Import({
        SecurityConfig.class,
        GatewaySecurityInstrumentation.class,
        GatewayJwtIntegrationTest.JwtTestConfiguration.class
})
@ImportAutoConfiguration({
        JwtAutoConfiguration.class,
        ServletSecurityAutoConfiguration.class,
        WebAutoConfiguration.class
})
class GatewayJwtIntegrationTest {

    private static final String ISSUER = "gatekeeper-api-management";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockitoBean
    private GatewayService gatewayService;

    @MockitoBean
    private GatewayAnalyticsPublisher analyticsPublisher;

    private String createToken(
            JwtEncoder encoder,
            String issuer,
            String audience,
            String role,
            Long organizationId,
            Instant issuedAt,
            Instant expiresAt
    ) {
        JwtClaimsSet.Builder claims =
                JwtClaimsSet.builder()
                        .issuer(issuer)
                        .subject("test-admin")
                        .id(UUID.randomUUID().toString())
                        .audience(List.of(audience))
                        .issuedAt(issuedAt)
                        .expiresAt(expiresAt)
                        .claim(JwtClaimNames.ROLE, role);

        if (organizationId != null) {
            claims.claim(
                    JwtClaimNames.ORGANIZATION_ID,
                    organizationId
            );
        }

        JwsHeader header = JwsHeader
                .with(SignatureAlgorithm.RS256)
                .type("JWT")
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(
                        header,
                        claims.build()
                )
        ).getTokenValue();
    }

    private String createToken(
            String audience,
            String role,
            Long organizationId
    ) {
        Instant now = Instant.now();

        return createToken(
                jwtEncoder,
                ISSUER,
                audience,
                role,
                organizationId,
                now,
                now.plusSeconds(600)
        );
    }

    @Test
    void shouldAcceptValidOrganizationAdminToken() throws Exception {
        String token = createToken(
                JwtAudiences.GATEWAY,
                GatekeeperRoles.ORGANIZATION_ADMIN,
                1L
        );

        when(gatewayService.handle(
                any(HttpServletRequest.class)
        )).thenReturn(
                ResponseEntity.ok(new byte[0])
        );

        mockMvc.perform(get("/orders")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isOk());

        verify(gatewayService)
                .handle(any(HttpServletRequest.class));

        GatewayAnalyticsEvent event =
                captureAnalyticsEvent();

        assertEquals(200, event.statusCode());

        assertEquals(
                AuthenticationOutcome.AUTHENTICATED,
                event.authenticationOutcome()
        );

        assertEquals(
                GatewayOutcome.SUCCESS,
                event.outcome()
        );

        assertEquals(1L, event.organizationId());

        assertNull(event.routeDatabaseId());

        long totalDuration =
                event.timings().totalDurationNanos();

        assertMeasuredDuration(
                event.timings().authenticationDurationNanos(),
                totalDuration
        );

        assertMeasuredDuration(
                event.timings().authorizationDurationNanos(),
                totalDuration
        );

        assertNull(
                event.timings().gatewayDurationNanos()
        );
    }

    @Test
    void shouldRejectWrongAudience() throws Exception {
        String token = createToken(
                JwtAudiences.MANAGEMENT,
                GatekeeperRoles.ORGANIZATION_ADMIN,
                1L
        );

        mockMvc.perform(get("/orders")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(gatewayService);

        assertInvalidAuthenticationEvent();
    }

    @Test
    void shouldRejectExpiredToken() throws Exception {
        Instant now = Instant.now();

        String token = createToken(
                jwtEncoder,
                ISSUER,
                JwtAudiences.GATEWAY,
                GatekeeperRoles.ORGANIZATION_ADMIN,
                1L,
                now.minusSeconds(600),
                now.minusSeconds(120)
        );

        mockMvc.perform(get("/orders")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(gatewayService);

        assertInvalidAuthenticationEvent();
    }

    @Test
    void shouldRejectWrongIssuer() throws Exception {
        Instant now = Instant.now();

        String token = createToken(
                jwtEncoder,
                "unknown-issuer",
                JwtAudiences.GATEWAY,
                GatekeeperRoles.ORGANIZATION_ADMIN,
                1L,
                now,
                now.plusSeconds(600)
        );

        mockMvc.perform(get("/orders")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(gatewayService);

        assertInvalidAuthenticationEvent();
    }

    @Test
    void shouldRejectMissingOrganizationId() throws Exception {
        String token = createToken(
                JwtAudiences.GATEWAY,
                GatekeeperRoles.ORGANIZATION_ADMIN,
                null
        );

        mockMvc.perform(get("/orders")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(gatewayService);

        assertInvalidAuthenticationEvent();
    }

    @Test
    void shouldRejectSuperAdmin() throws Exception {
        String token = createToken(
                JwtAudiences.GATEWAY,
                GatekeeperRoles.SUPER_ADMIN,
                null
        );

        mockMvc.perform(get("/orders")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isForbidden());

        verifyNoInteractions(gatewayService);

        GatewayAnalyticsEvent event =
                captureAnalyticsEvent();

        assertEquals(403, event.statusCode());

        assertEquals(
                AuthenticationOutcome.ACCESS_DENIED,
                event.authenticationOutcome()
        );

        assertEquals(
                GatewayOutcome.ACCESS_DENIED,
                event.outcome()
        );

        assertNull(event.organizationId());

        assertNull(event.routeDatabaseId());

        long totalDuration =
                event.timings().totalDurationNanos();

        assertMeasuredDuration(
                event.timings().authenticationDurationNanos(),
                totalDuration
        );

        assertMeasuredDuration(
                event.timings().authorizationDurationNanos(),
                totalDuration
        );

        assertNull(
                event.timings().gatewayDurationNanos()
        );
    }

    @Test
    void shouldRejectTokenSignedWithDifferentKey() throws Exception {
        KeyPairGenerator generator =
                KeyPairGenerator.getInstance("RSA");

        generator.initialize(2048);

        KeyPair otherKeyPair = generator.generateKeyPair();

        JwtEncoder otherEncoder =
                NimbusJwtEncoder.withKeyPair(
                                (RSAPublicKey) otherKeyPair.getPublic(),
                                (RSAPrivateKey) otherKeyPair.getPrivate()
                        )
                        .algorithm(SignatureAlgorithm.RS256)
                        .build();

        Instant now = Instant.now();

        String token = createToken(
                otherEncoder,
                ISSUER,
                JwtAudiences.GATEWAY,
                GatekeeperRoles.ORGANIZATION_ADMIN,
                1L,
                now,
                now.plusSeconds(600)
        );

        mockMvc.perform(get("/orders")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(gatewayService);

        assertInvalidAuthenticationEvent();
    }

    @Test
    void shouldRejectMalformedToken() throws Exception {
        mockMvc.perform(get("/orders")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer invalid-token"
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(gatewayService);

        assertInvalidAuthenticationEvent();
    }

    @Test
    void shouldRecordMissingCredentials() throws Exception {
        mockMvc.perform(get("/orders"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(gatewayService);

        GatewayAnalyticsEvent event =
                captureAnalyticsEvent();

        assertEquals(401, event.statusCode());

        assertEquals(
                AuthenticationOutcome.MISSING_CREDENTIALS,
                event.authenticationOutcome()
        );

        assertEquals(
                GatewayOutcome.AUTHENTICATION_REQUIRED,
                event.outcome()
        );

        assertNull(event.organizationId());

        assertNull(event.routeDatabaseId());

        assertNull(
                event.timings().authenticationDurationNanos()
        );

        assertMeasuredDuration(
                event.timings().authorizationDurationNanos(),
                event.timings().totalDurationNanos()
        );

        assertNull(
                event.timings().gatewayDurationNanos()
        );
    }

    @Test
    void shouldRecordMalformedBearerHeader() throws Exception {
        mockMvc.perform(get("/orders")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer"
                        ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(gatewayService);

        GatewayAnalyticsEvent event =
                captureAnalyticsEvent();

        assertEquals(401, event.statusCode());

        assertEquals(
                AuthenticationOutcome.INVALID_CREDENTIALS,
                event.authenticationOutcome()
        );

        assertEquals(
                GatewayOutcome.AUTHENTICATION_FAILED,
                event.outcome()
        );

        assertNull(event.organizationId());

        assertNull(event.routeDatabaseId());

        assertNull(
                event.timings().authenticationDurationNanos()
        );

        assertNull(
                event.timings().authorizationDurationNanos()
        );

        assertNull(
                event.timings().gatewayDurationNanos()
        );
    }

    @Test
    void shouldAttributeUnmatchedRequestToOrganization() throws Exception {
        String token = createToken(
                JwtAudiences.GATEWAY,
                GatekeeperRoles.ORGANIZATION_ADMIN,
                1L
        );

        when(gatewayService.handle(
                any(HttpServletRequest.class)
        )).thenReturn(
                ResponseEntity.notFound().build()
        );

        mockMvc.perform(get("/unknown-route")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer " + token
                        ))
                .andExpect(status().isNotFound());

        verify(gatewayService)
                .handle(any(HttpServletRequest.class));


        GatewayAnalyticsEvent event =
                captureAnalyticsEvent();

        assertEquals(404, event.statusCode());

        assertEquals(1L, event.organizationId());

        assertNull(event.routeDatabaseId());

        assertEquals(
                AuthenticationOutcome.AUTHENTICATED,
                event.authenticationOutcome()
        );

        assertEquals(
                GatewayOutcome.ROUTE_NOT_FOUND,
                event.outcome()
        );

        assertMeasuredDuration(
                event.timings().authenticationDurationNanos(),
                event.timings().totalDurationNanos()
        );

        assertMeasuredDuration(
                event.timings().authorizationDurationNanos(),
                event.timings().totalDurationNanos()
        );

        assertNull(
                event.timings().gatewayDurationNanos()
        );
    }

    private GatewayAnalyticsEvent captureAnalyticsEvent() {
        ArgumentCaptor<GatewayAnalyticsEvent> captor =
                ArgumentCaptor.forClass(
                        GatewayAnalyticsEvent.class
                );

        verify(analyticsPublisher, times(1))
                .publish(captor.capture());

        return captor.getValue();
    }

    private void assertMeasuredDuration(
            Long duration,
            long totalDuration
    ) {
        assertNotNull(duration);

        assertTrue(duration >= 0);

        assertTrue(duration <= totalDuration);
    }

    private void assertInvalidAuthenticationEvent() {
        GatewayAnalyticsEvent event =
                captureAnalyticsEvent();

        assertEquals(401, event.statusCode());

        assertEquals(
                AuthenticationOutcome.INVALID_CREDENTIALS,
                event.authenticationOutcome()
        );

        assertEquals(
                GatewayOutcome.AUTHENTICATION_FAILED,
                event.outcome()
        );

        assertNull(event.organizationId());

        assertNull(event.routeDatabaseId());

        assertMeasuredDuration(
                event.timings().authenticationDurationNanos(),
                event.timings().totalDurationNanos()
        );

        assertNull(
                event.timings().authorizationDurationNanos()
        );

        assertNull(
                event.timings().gatewayDurationNanos()
        );
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class JwtTestConfiguration {

        @Bean
        KeyPair testKeyPair() throws Exception {
            KeyPairGenerator generator =
                    KeyPairGenerator.getInstance("RSA");

            generator.initialize(2048);

            return generator.generateKeyPair();
        }

        @Bean
        RSAPublicKey jwtPublicKey(KeyPair testKeyPair) {
            return (RSAPublicKey) testKeyPair.getPublic();
        }

        @Bean
        JwtEncoder jwtEncoder(KeyPair testKeyPair) {
            return NimbusJwtEncoder.withKeyPair(
                            (RSAPublicKey) testKeyPair.getPublic(),
                            (RSAPrivateKey) testKeyPair.getPrivate()
                    )
                    .algorithm(SignatureAlgorithm.RS256)
                    .build();
        }

        @Bean
        GatewayAnalyticsFilter gatewayAnalyticsFilter(
                GatewayAnalyticsPublisher analyticsPublisher
        ) {
            return new GatewayAnalyticsFilter(
                    "gateway-test-01",
                    analyticsPublisher
            );
        }
    }
}