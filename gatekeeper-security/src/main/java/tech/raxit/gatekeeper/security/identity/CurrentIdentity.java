package tech.raxit.gatekeeper.security.identity;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tech.raxit.gatekeeper.contracts.security.GatekeeperRoles;
import tech.raxit.gatekeeper.contracts.security.JwtClaimNames;

public class CurrentIdentity {

    public Jwt getJwt() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
                || !jwtAuthentication.isAuthenticated()) {

            throw new AuthenticationCredentialsNotFoundException(
                    "Authenticated JWT identity is required"
            );
        }

        return jwtAuthentication.getToken();
    }

    public String getUsername() {
        return getJwt().getSubject();
    }

    public String getRole() {
        return getJwt().getClaimAsString(
                JwtClaimNames.ROLE
        );
    }

    public boolean hasRole(String role) {
        return role.equals(getRole());
    }

    public boolean isSuperAdmin() {
        return hasRole(
                GatekeeperRoles.SUPER_ADMIN
        );
    }

    public boolean isOrganizationAdmin() {
        return hasRole(
                GatekeeperRoles.ORGANIZATION_ADMIN
        );
    }

    public boolean isGatewayService() {
        return hasRole(
                GatekeeperRoles.GATEWAY_SERVICE
        );
    }

    public Long getRequiredOrganizationId() {
        Jwt jwt = getJwt();

        String role = jwt.getClaimAsString(
                JwtClaimNames.ROLE
        );

        if (!GatekeeperRoles.ORGANIZATION_ADMIN.equals(role)) {
            throw new AccessDeniedException(
                    "Organization administrator identity is required"
            );
        }

        Object value = jwt.getClaims().get(
                JwtClaimNames.ORGANIZATION_ID
        );

        return switch (value) {
            case Long id when id > 0 -> id;

            case Integer id when id > 0 -> id.longValue();

            case null, default -> throw new AccessDeniedException(
                    "Valid organization identity is required"
            );
        };
    }
}
