package tech.raxit.gatekeeper.security.validator;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import tech.raxit.gatekeeper.contracts.security.GatekeeperRoles;
import tech.raxit.gatekeeper.contracts.security.JwtClaimNames;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

public final class JwtClaimsValidator implements OAuth2TokenValidator<Jwt> {

    private static final Set<String> ALLOWED_ROLES =
            Set.of(
                    GatekeeperRoles.SUPER_ADMIN,
                    GatekeeperRoles.ORGANIZATION_ADMIN,
                    GatekeeperRoles.GATEWAY_SERVICE
            );

    private final Duration maxTokenLifetime;

    private final Duration clockSkew;

    private final Clock clock;

    public JwtClaimsValidator(
            Duration maxTokenLifetime,
            Duration clockSkew,
            Clock clock
    ) {
        this.maxTokenLifetime = maxTokenLifetime;
        this.clockSkew = clockSkew;
        this.clock = clock;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {

        // 1. Validate subject
        String subject = jwt.getSubject();

        if (subject == null || subject.isBlank()) {
            return failure("Token subject is required");
        }

        // 2. Validate JWT identifier
        String jwtId = jwt.getId();

        if (jwtId == null || jwtId.isBlank()) {
            return failure("Token identifier is required");
        }

        // 3. Validate required timestamps
        Instant issuedAt = jwt.getIssuedAt();
        Instant expiresAt = jwt.getExpiresAt();

        if (issuedAt == null || expiresAt == null) {
            return failure(
                    "Token issue and expiration timestamps are required"
            );
        }

        // 4. Validate timestamp ordering
        if (!expiresAt.isAfter(issuedAt)) {
            return failure(
                    "Token expiration must be after its issue time"
            );
        }

        // 5. Validate future issue time
        Instant now = clock.instant();

        if (issuedAt.isAfter(now.plus(clockSkew))) {
            return failure(
                    "Token issue time is in the future"
            );
        }

        // 6. Validate maximum token lifetime
        Duration tokenLifetime =
                Duration.between(issuedAt, expiresAt);

        if (tokenLifetime.compareTo(maxTokenLifetime) > 0) {
            return failure(
                    "Token lifetime exceeds the permitted maximum"
            );
        }

        // 7. Validate optional not-before timestamp
        Instant notBefore = jwt.getNotBefore();

        if (notBefore != null && !notBefore.isBefore(expiresAt)) {
            return failure(
                    "Token validity period is invalid"
            );
        }

        // 8. Validate role
        Object roleClaim =
                jwt.getClaims().get(JwtClaimNames.ROLE);

        if (!(roleClaim instanceof String role) || !ALLOWED_ROLES.contains(role)) {
            return failure("Token role is invalid");
        }

        // 9. Validate organization claim
        Object organizationId = jwt.getClaims()
                .get(JwtClaimNames.ORGANIZATION_ID);

        if (GatekeeperRoles.ORGANIZATION_ADMIN.equals(role)) {
            if (!isValidOrganizationId(organizationId)) {
                return failure(
                        "Organization administrator requires a valid organization ID"
                );
            }

        } else if (organizationId != null) {
            return failure(
                    "Platform or service identity must not contain an organization ID"
            );
        }

        return OAuth2TokenValidatorResult.success();
    }

    private boolean isValidOrganizationId(Object value) {
        return switch (value) {
            case Long id -> id > 0;
            case Integer id -> id > 0;
            case null, default -> false;
        };
    }

    private OAuth2TokenValidatorResult failure(String description) {
        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error(
                        "invalid_token",
                        description,
                        null
                )
        );
    }
}