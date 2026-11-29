package tech.raxit.gatekeeper.gateway.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import tech.raxit.gatekeeper.web.exception.ApiException;

@Getter
public class GatewayPolicyException extends ApiException {
    private final String outcome;

    public GatewayPolicyException(HttpStatus status, String message, String outcome) {
        super(status, message);
        this.outcome = outcome;
    }
}
