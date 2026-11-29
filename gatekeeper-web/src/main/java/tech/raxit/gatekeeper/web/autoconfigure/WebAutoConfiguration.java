package tech.raxit.gatekeeper.web.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Import;
import tech.raxit.gatekeeper.web.exception.GlobalExceptionHandler;

@AutoConfiguration
@ConditionalOnWebApplication(
        type = ConditionalOnWebApplication.Type.SERVLET
)
@Import(GlobalExceptionHandler.class)
public class WebAutoConfiguration {
}