package tech.raxit.gatekeeper.security.autoconfigure;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import tech.raxit.gatekeeper.contracts.security.JwtAudiences;
import tech.raxit.gatekeeper.security.config.properties.JwtProperties;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

public class JwtAutoConfigurationTest {

    private static JwtEncoder jwtEncoder;

    private static JwtDecoder jwtDecoder;

    @BeforeAll
    static void setUp() throws Exception {

        KeyPairGenerator generator =
                KeyPairGenerator.getInstance("RSA");

        generator.initialize(2048);

        KeyPair keyPair = generator.generateKeyPair();

        RSAPublicKey publicKey =
                (RSAPublicKey) keyPair.getPublic();

        RSAPrivateKey privateKey =
                (RSAPrivateKey) keyPair.getPrivate();

        JwtProperties properties = new JwtProperties(
                new ByteArrayResource(publicKey.getEncoded()),
                "gatekeeper-api-management",
                JwtAudiences.MANAGEMENT,
                Duration.ofSeconds(30),
                Duration.ofHours(1)
        );

        jwtEncoder = NimbusJwtEncoder
                .withKeyPair(publicKey, privateKey)
                .algorithm(SignatureAlgorithm.RS256)
                .build();

        jwtDecoder = new JwtAutoConfiguration()
                .jwtDecoder(publicKey, properties);
    }

    private static String generateToken(
            JwtEncoder encoder,
            Instant issuedAt,
            Instant expiresAt
    ) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("gatekeeper-api-management")
                .subject("test-admin")
                .audience(
                        List.of("gatekeeper-management")
                )
                .issuedAt(issuedAt)
                .notBefore(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("role", "ORGANIZATION_ADMIN")
                .claim("organizationId", 1L)
                .build();

        JwsHeader header = JwsHeader
                .with(SignatureAlgorithm.RS256)
                .build();

        return encoder
                .encode(
                        JwtEncoderParameters.from(
                                header,
                                claims
                        )
                )
                .getTokenValue();
    }

    private String generateCustomToken(
            Consumer<JwtClaimsSet.Builder> customizer
    ) {
        Instant now = Instant.now();

        JwtClaimsSet.Builder builder =
                JwtClaimsSet.builder()
                        .issuer("gatekeeper-api-management")
                        .subject("test-admin")
                        .audience(
                                List.of("gatekeeper-management")
                        )
                        .issuedAt(now)
                        .notBefore(now)
                        .expiresAt(now.plusSeconds(300))
                        .id(UUID.randomUUID().toString())
                        .claim("role", "ORGANIZATION_ADMIN")
                        .claim("organizationId", 1L);

        customizer.accept(builder);

        return jwtEncoder
                .encode(
                        JwtEncoderParameters.from(
                                JwsHeader
                                        .with(SignatureAlgorithm.RS256)
                                        .build(),
                                builder.build()
                        )
                )
                .getTokenValue();
    }

    @Test
    void shouldEncodeAndDecodeJwt() {
        Instant now = Instant.now();

        String token = generateToken(
                jwtEncoder,
                now,
                now.plusSeconds(300)
        );

        Jwt jwt = jwtDecoder.decode(token);

        assertEquals(
                "RS256",
                jwt.getHeaders().get("alg")
        );

        assertEquals(
                "test-admin",
                jwt.getSubject()
        );

        assertEquals(
                "ORGANIZATION_ADMIN",
                jwt.getClaimAsString("role")
        );

        assertEquals(
                1L,
                ((Number) jwt.getClaim("organizationId")).longValue()
        );
    }

    @Test
    void shouldRejectTamperedToken() {
        Instant now = Instant.now();

        String token = generateToken(
                jwtEncoder,
                now,
                now.plusSeconds(300)
        );

        String[] parts = token.split("\\.");

        char replacement =
                parts[2].charAt(0) == 'A'
                        ? 'B'
                        : 'A';

        parts[2] = replacement
                + parts[2].substring(1);

        String tamperedToken = String.join(".", parts);

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(tamperedToken)
        );
    }

    @Test
    void shouldRejectExpiredToken() {
        Instant now = Instant.now();

        String token = generateToken(
                jwtEncoder,
                now.minusSeconds(600),
                now.minusSeconds(300)
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectTokenSignedByAnotherKey() throws Exception {
        KeyPairGenerator generator =
                KeyPairGenerator.getInstance("RSA");

        generator.initialize(2048);

        KeyPair anotherKeyPair = generator.generateKeyPair();

        JwtEncoder anotherEncoder = NimbusJwtEncoder
                .withKeyPair(
                        (RSAPublicKey) anotherKeyPair.getPublic(),
                        (RSAPrivateKey) anotherKeyPair.getPrivate()
                )
                .algorithm(SignatureAlgorithm.RS256)
                .build();

        Instant now = Instant.now();

        String token = generateToken(
                anotherEncoder,
                now,
                now.plusSeconds(300)
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectInvalidIssuer() {
        String token = generateCustomToken(
                builder -> builder.issuer(
                        "untrusted-issuer"
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectInvalidAudience() {
        String token = generateCustomToken(
                builder -> builder.audience(
                        List.of("gatekeeper-gateway")
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldAcceptMultipleAudiences() {
        String token = generateCustomToken(
                builder -> builder.audience(
                        List.of(
                                "gatekeeper-management",
                                "gatekeeper-analytics"
                        )
                )
        );

        assertDoesNotThrow(
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectMissingExpiration() {
        String token = generateCustomToken(
                builder -> builder.claims(
                        claims -> claims.remove("exp")
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectExcessiveTokenLifetime() {
        String token = generateCustomToken(
                builder -> builder.expiresAt(
                        Instant.now().plusSeconds(7200)
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectFutureIssuedAt() {
        String token = generateCustomToken(
                builder -> builder.issuedAt(
                        Instant.now().plusSeconds(120)
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectFutureNotBefore() {
        String token = generateCustomToken(
                builder -> builder.notBefore(
                        Instant.now().plusSeconds(120)
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectInvalidRole() {
        String token = generateCustomToken(
                builder -> builder.claim(
                        "role",
                        "UNKNOWN_ROLE"
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectMissingOrganizationId() {
        String token = generateCustomToken(
                builder -> builder.claims(
                        claims -> claims.remove(
                                "organizationId"
                        )
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectInvalidOrganizationId() {
        String token = generateCustomToken(
                builder -> builder.claim(
                        "organizationId",
                        -1L
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldRejectMissingJwtId() {
        String token = generateCustomToken(
                builder -> builder.claims(
                        claims -> claims.remove("jti")
                )
        );

        assertThrows(
                JwtException.class,
                () -> jwtDecoder.decode(token)
        );
    }

    @Test
    void shouldAcceptGatewayServiceIdentity() {
        String token = generateCustomToken(
                builder -> builder
                        .claim("role", "GATEWAY_SERVICE")
                        .claims(claims ->
                                claims.remove("organizationId")
                        )
        );

        assertDoesNotThrow(
                () -> jwtDecoder.decode(token)
        );
    }
}
