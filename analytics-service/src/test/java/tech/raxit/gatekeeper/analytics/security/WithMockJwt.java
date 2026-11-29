package tech.raxit.gatekeeper.analytics.security;

import org.springframework.security.test.context.support.WithSecurityContext;
import tech.raxit.gatekeeper.contracts.security.GatekeeperRoles;

import java.lang.annotation.*;

@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@WithSecurityContext(
        factory = WithMockJwtSecurityContextFactory.class
)
public @interface WithMockJwt {

    String subject() default "test-user";

    String role() default GatekeeperRoles.SUPER_ADMIN;

    long organizationId() default -1L;
}