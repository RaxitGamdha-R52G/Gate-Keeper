package tech.raxit.gatekeeper.web.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import tech.raxit.gatekeeper.web.dto.response.ExceptionResponseDto;

import java.time.Instant;

public final class ExceptionResponseFactory {

    private ExceptionResponseFactory() {
    }

    public static ExceptionResponseDto create(
            HttpStatusCode status,
            String message,
            String requestURI
    ) {
        return new ExceptionResponseDto(
                Instant.now(),
                status.value(),
                getReasonPhrase(status),
                message,
                requestURI
        );
    }

    public static String getReasonPhrase(HttpStatusCode status) {

        HttpStatus httpStatus =
                HttpStatus.resolve(status.value());

        return httpStatus != null
                ? httpStatus.getReasonPhrase()
                : "HTTP Error";
    }
}