package tech.raxit.gatekeeper.analytics.security;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.test.context.support.WithSecurityContextFactory;
import tech.raxit.gatekeeper.contracts.security.JwtClaimNames;
import tech.raxit.gatekeeper.contracts.security.JwtAudiences;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class WithMockJwtSecurityContextFactory
        implements WithSecurityContextFactory<WithMockJwt> {

    @Override
    public SecurityContext createSecurityContext(
            WithMockJwt annotation
    ) {
        Instant now = Instant.now();

        Jwt.Builder builder = Jwt.withTokenValue("mock-jwt")
                .header("alg", "RS256")
                .header("typ", "JWT")
                .subject(annotation.subject())
                .issuer("gatekeeper-api-management")
                .audience(List.of(JwtAudiences.ANALYTICS))
                .claim("jti", UUID.randomUUID().toString())
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(now.plusSeconds(3600))
                .claim(JwtClaimNames.ROLE, annotation.role());

        if (annotation.organizationId() != -1L) {
            builder.claim(
                    JwtClaimNames.ORGANIZATION_ID,
                    annotation.organizationId()
            );
        }

        Jwt jwt = builder.build();

        JwtAuthenticationToken authentication =
                new JwtAuthenticationToken(
                        jwt,
                        List.of(
                                new SimpleGrantedAuthority(
                                        "ROLE_" + annotation.role()
                                )
                        )
                );

        SecurityContext context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(authentication);

        return context;
    }
}