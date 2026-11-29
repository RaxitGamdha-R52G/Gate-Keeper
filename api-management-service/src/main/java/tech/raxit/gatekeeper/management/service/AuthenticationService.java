package tech.raxit.gatekeeper.management.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.raxit.gatekeeper.contracts.security.GatekeeperRoles;
import tech.raxit.gatekeeper.contracts.security.JwtAudiences;
import tech.raxit.gatekeeper.contracts.security.JwtClaimNames;
import tech.raxit.gatekeeper.management.config.properties.JwtIssuerProperties;
import tech.raxit.gatekeeper.management.dto.request.LoginRequest;
import tech.raxit.gatekeeper.management.dto.response.LoginResponse;
import tech.raxit.gatekeeper.management.entity.ManagementUser;
import tech.raxit.gatekeeper.management.entity.enums.OrganizationStatus;
import tech.raxit.gatekeeper.management.repository.ManagementUserRepository;
import tech.raxit.gatekeeper.security.config.properties.JwtProperties;
import tech.raxit.gatekeeper.web.exception.ApiException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthenticationService {

    private final ManagementUserRepository managementUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;

    private final JwtProperties jwtProperties;
    private final JwtIssuerProperties jwtIssuerProperties;

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {

        ManagementUser user = managementUserRepository
                .findByUsername(request.username())
                .orElseThrow(this::invalidCredentials);

        if (!user.isEnabled() || !passwordEncoder.matches(
                request.password(),
                user.getPasswordHash()
        )) {
            throw invalidCredentials();
        }

        if (user.getOrganization() != null && user.getOrganization().getStatus() != OrganizationStatus.ACTIVE) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "The organization is not active"
            );
        }

        Instant issuedAt = Instant.now();

        long expirationSeconds =
                jwtIssuerProperties.expirationSeconds();

        String role = user.getRole().getName();

        Long organizationId =
                user.getOrganization() == null
                        ? null
                        : user.getOrganization().getId();

        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuer())
                .subject(user.getUsername())
                .audience(resolveAudiences(role))
                .issuedAt(issuedAt)
                .notBefore(issuedAt)
                .expiresAt(
                        issuedAt.plusSeconds(expirationSeconds)
                )
                .id(UUID.randomUUID().toString())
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

        String token = jwtEncoder
                .encode(
                        JwtEncoderParameters.from(
                                header,
                                claims.build()
                        )
                )
                .getTokenValue();

        return new LoginResponse(
                token,
                "Bearer",
                expirationSeconds,
                role,
                organizationId
        );
    }

    private ApiException invalidCredentials() {
        return new ApiException(
                HttpStatus.UNAUTHORIZED,
                "Invalid username or password"
        );
    }

    private List<String> resolveAudiences(String role) {
        return switch (role) {

            case GatekeeperRoles.SUPER_ADMIN -> List.of(
                    JwtAudiences.MANAGEMENT,
                    JwtAudiences.ANALYTICS
            );

            case GatekeeperRoles.ORGANIZATION_ADMIN -> List.of(
                    JwtAudiences.MANAGEMENT,
                    JwtAudiences.ANALYTICS,
                    JwtAudiences.GATEWAY
            );

            case GatekeeperRoles.GATEWAY_SERVICE -> List.of(
                    JwtAudiences.MANAGEMENT
            );

            default -> throw new IllegalStateException(
                    "Unsupported authentication role"
            );
        };
    }
}
