package tech.raxit.gatekeeper.analytics.validator;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tech.raxit.gatekeeper.analytics.dto.request.AnalyticsFilter;
import tech.raxit.gatekeeper.web.exception.ApiException;

import java.time.Duration;

@Component
public class AnalyticsQueryValidator {

    private final Duration maxRange;

    public AnalyticsQueryValidator(
            @Value("${gatekeeper.analytics.query.max-range}") Duration maxRange
    ) {
        if (maxRange.isNegative() || maxRange.isZero()) {
            throw new IllegalArgumentException(
                    "Maximum analytics query range must be positive"
            );
        }

        this.maxRange = maxRange;
    }

    public void validate(AnalyticsFilter filter) {

        require(
                filter != null,
                "Analytics filter is required"
        );

        require(
                filter.from() != null,
                "Starting timestamp is required"
        );

        require(
                filter.to() != null,
                "Ending timestamp is required"
        );

        require(
                filter.from().isBefore(filter.to()),
                "Starting timestamp must be before ending timestamp"
        );

        Duration requestedRange = Duration.between(
                filter.from(),
                filter.to()
        );

        require(
                requestedRange.compareTo(maxRange) <= 0,
                "Requested time range exceeds maximum allowed range"
        );

        if (filter.organizationId() != null) {
            require(
                    filter.organizationId() > 0,
                    "Organization ID must be positive"
            );
        }

        if (filter.routeDatabaseId() != null) {
            require(
                    filter.routeDatabaseId() > 0,
                    "Route database ID must be positive"
            );
        }

        validateOptionalText(
                filter.gatewayInstanceId(),
                "Gateway instance ID",
                128
        );

        validateOptionalText(
                filter.httpMethod(),
                "HTTP method",
                32
        );
    }

    private void validateOptionalText(
            String value,
            String fieldName,
            int maxLength
    ) {
        if (value == null) {
            return;
        }

        require(
                !value.isBlank(),
                fieldName + " must not be blank"
        );

        require(
                value.length() <= maxLength,
                fieldName + " exceeds maximum length"
        );
    }

    private void require(
            boolean condition,
            String message
    ) {
        if (!condition) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    message
            );
        }
    }
}