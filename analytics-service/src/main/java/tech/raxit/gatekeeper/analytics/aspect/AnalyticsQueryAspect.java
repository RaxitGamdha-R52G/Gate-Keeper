package tech.raxit.gatekeeper.analytics.aspect;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tech.raxit.gatekeeper.analytics.dto.request.AnalyticsFilter;
import tech.raxit.gatekeeper.analytics.security.AnalyticsAuthorization;
import tech.raxit.gatekeeper.analytics.validator.AnalyticsQueryValidator;

@Aspect
@Component
@RequiredArgsConstructor
@Order(Ordered.LOWEST_PRECEDENCE)
public class AnalyticsQueryAspect {

    private final AnalyticsQueryValidator queryValidator;
    private final AnalyticsAuthorization analyticsAuthorization;

    @Around(value = """
            within(tech.raxit.gatekeeper.analytics.service.AnalyticsQueryService)
            && args(filter, ..)
            """,
            argNames = "joinPoint,filter"
    )
    public Object authorizeQuery(
            ProceedingJoinPoint joinPoint,
            AnalyticsFilter filter
    ) throws Throwable {

        queryValidator.validate(filter);

        AnalyticsFilter authorizedFilter =
                analyticsAuthorization.authorize(filter);

        Object[] arguments = joinPoint.getArgs().clone();

        arguments[0] = authorizedFilter;

        return joinPoint.proceed(arguments);
    }
}
