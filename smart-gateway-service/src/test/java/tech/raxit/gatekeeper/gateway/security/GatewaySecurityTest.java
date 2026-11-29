package tech.raxit.gatekeeper.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tech.raxit.gatekeeper.contracts.security.GatekeeperRoles;
import tech.raxit.gatekeeper.gateway.config.SecurityConfig;
import tech.raxit.gatekeeper.gateway.controller.GatewayController;
import tech.raxit.gatekeeper.gateway.controller.HealthController;
import tech.raxit.gatekeeper.gateway.service.GatewayService;
import tech.raxit.gatekeeper.security.autoconfigure.JwtAutoConfiguration;
import tech.raxit.gatekeeper.security.autoconfigure.ServletSecurityAutoConfiguration;
import tech.raxit.gatekeeper.web.autoconfigure.WebAutoConfiguration;

import java.security.interfaces.RSAPublicKey;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = {
                GatewayController.class,
                HealthController.class
        },
        properties = {
                "security.jwt.enabled=true",
                "security.jwt.public-key=classpath:public.pem",
                "security.jwt.issuer=gatekeeper-api-management",
                "security.jwt.audience=gatekeeper-gateway",
                "security.jwt.clock-skew=30s",
                "security.jwt.max-token-lifetime=1h"
        }
)
@Import({
        SecurityConfig.class,
        JwtAutoConfiguration.class,
        ServletSecurityAutoConfiguration.class,
        WebAutoConfiguration.class
})
class GatewaySecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GatewayService gatewayService;

    @MockitoBean
    private RSAPublicKey jwtPublicKey;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void shouldAllowHealthWithoutAuthentication() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk());
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(get("/orders"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectSuperAdmin() throws Exception {
        mockMvc.perform(get("/orders")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority(
                                        "ROLE_" + GatekeeperRoles.SUPER_ADMIN
                                )
                        )))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectGatewayService() throws Exception {
        mockMvc.perform(get("/orders")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority(
                                        "ROLE_" + GatekeeperRoles.GATEWAY_SERVICE
                                )
                        )))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldAllowOrganizationAdmin() throws Exception {
        mockMvc.perform(get("/orders")
                        .with(jwt()
                                .jwt(token -> token
                                        .subject("admin")
                                        .claim("organizationId", 1L)
                                        .claim("role",
                                                GatekeeperRoles.ORGANIZATION_ADMIN)
                                )
                                .authorities(
                                        new SimpleGrantedAuthority(
                                                "ROLE_" +
                                                        GatekeeperRoles.ORGANIZATION_ADMIN
                                        )
                                )))
                .andExpect(status().isOk());
    }
}