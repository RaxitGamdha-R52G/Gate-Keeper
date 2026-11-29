package tech.raxit.gatekeeper.analytics.security;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import tech.raxit.gatekeeper.analytics.dto.request.AnalyticsFilter;
import tech.raxit.gatekeeper.security.identity.CurrentIdentity;

import java.util.Objects;

@Component
@RequiredArgsConstructor
public class AnalyticsAuthorization {
    private final CurrentIdentity currentIdentity;

    public AnalyticsFilter authorize(AnalyticsFilter filter) {
        if (currentIdentity.isSuperAdmin()) {
            return filter;
        }

        if (!currentIdentity.isOrganizationAdmin()) {
            throw new AccessDeniedException(
                    "Analytics access is denied"
            );
        }

        Long organizationId =
                currentIdentity.getRequiredOrganizationId();

        if (filter.organizationId() != null
                && !Objects.equals(
                filter.organizationId(),
                organizationId
        )) {

            throw new AccessDeniedException(
                    "Access to this organization's analytics is denied"
            );
        }

        return new AnalyticsFilter(
                filter.from(),
                filter.to(),
                organizationId,
                filter.routeDatabaseId(),
                filter.gatewayInstanceId(),
                filter.httpMethod()
        );
    }
}