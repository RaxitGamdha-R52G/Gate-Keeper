package tech.raxit.gatekeeper.management.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tech.raxit.gatekeeper.management.entity.Organization;
import tech.raxit.gatekeeper.management.repository.OrganizationRepository;
import tech.raxit.gatekeeper.security.identity.CurrentIdentity;
import tech.raxit.gatekeeper.web.exception.ApiException;

@Component
@RequiredArgsConstructor
public class TenantContext {

    private final OrganizationRepository organizationRepository;
    private final CurrentIdentity currentIdentity;

    @Transactional(readOnly = true)
    public Organization getOrganization() {
        Long organizationId =
                currentIdentity.getRequiredOrganizationId();

        Organization organization =
                organizationRepository.findById(organizationId)
                        .orElseThrow(() -> new ApiException(
                                HttpStatus.FORBIDDEN,
                                "Organization does not exist"
                        ));

        boolean isAllowed = switch (organization.getStatus()) {
            case ACTIVE, INACTIVE -> true;
            default -> false;
        };

        if (!isAllowed) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "The organization is not active"
            );
        }

        return organization;
    }
}