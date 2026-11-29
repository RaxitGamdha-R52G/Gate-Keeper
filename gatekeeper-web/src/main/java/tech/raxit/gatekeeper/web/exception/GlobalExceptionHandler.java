package tech.raxit.gatekeeper.web.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tech.raxit.gatekeeper.web.dto.response.ExceptionResponseDto;
import tech.raxit.gatekeeper.web.dto.response.ValidationExceptionResponseDto;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    // Custom application exceptions
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ExceptionResponseDto> handleApiExceptions(
            ApiException exception,
            HttpServletRequest request
    ) {
        return generateExceptionResponse(
                exception.getStatus(),
                exception.getMessage(),
                request.getRequestURI()
        );
    }

    // Request body validation
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error ->
                        fieldErrors.putIfAbsent(
                                error.getField(),
                                error.getDefaultMessage()
                        )
                );

        ValidationExceptionResponseDto response =
                new ValidationExceptionResponseDto(
                        Instant.now(),
                        status.value(),
                        getReasonPhrase(status),
                        "Validation failed",
                        getRequestURI(request),
                        fieldErrors
                );

        return handleExceptionInternal(
                exception,
                response,
                headers,
                status,
                request
        );
    }

    // Invalid request parameter or path variable type
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        String message = "Invalid request parameter value";

        if (exception instanceof MethodArgumentTypeMismatchException mismatch) {
            message = "Invalid value for parameter: "
                    + mismatch.getName();
        }

        ExceptionResponseDto response =
                createExceptionResponse(
                        status,
                        message,
                        getRequestURI(request)
                );

        return handleExceptionInternal(
                exception,
                response,
                headers,
                status,
                request
        );
    }

    // Invalid JSON or unsupported request body values
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ExceptionResponseDto response =
                createExceptionResponse(
                        status,
                        "Request body is invalid or contains an unsupported value.",
                        getRequestURI(request)
                );

        return handleExceptionInternal(
                exception,
                response,
                headers,
                status,
                request
        );
    }

    // Request parameter binding failures
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ValidationExceptionResponseDto> handleBindingException(
            BindException exception,
            HttpServletRequest request
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error ->
                        fieldErrors.putIfAbsent(
                                error.getField(),
                                error.getDefaultMessage()
                        )
                );

        ValidationExceptionResponseDto response =
                new ValidationExceptionResponseDto(
                        Instant.now(),
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.getReasonPhrase(),
                        "Validation failed",
                        request.getRequestURI(),
                        fieldErrors
                );

        return ResponseEntity.badRequest().body(response);
    }

    // Bean validation outside normal MVC argument validation
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ExceptionResponseDto> handleConstraintViolation(
            ConstraintViolationException exception,
            HttpServletRequest request
    ) {
        log.error("Constraint violation", exception);

        return generateExceptionResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "A server-side validation error occurred",
                request.getRequestURI()
        );
    }

    // Spring Security authentication failures
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ExceptionResponseDto> handleAuthenticationException(
            AuthenticationException exception,
            HttpServletRequest request
    ) {
        return generateExceptionResponse(
                HttpStatus.UNAUTHORIZED,
                "Authentication is required or has failed",
                request.getRequestURI()
        );
    }

    // Spring Security authorization failures
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ExceptionResponseDto> handleAccessDeniedException(
            AccessDeniedException exception,
            HttpServletRequest request
    ) {
        return generateExceptionResponse(
                HttpStatus.FORBIDDEN,
                "You do not have permission to access this resource",
                request.getRequestURI()
        );
    }

    // Database query timeout
    @ExceptionHandler(QueryTimeoutException.class)
    public ResponseEntity<ExceptionResponseDto> handleQueryTimeoutException(
            QueryTimeoutException exception,
            HttpServletRequest request
    ) {
        log.warn("Database query timed out", exception);

        return generateExceptionResponse(
                HttpStatus.SERVICE_UNAVAILABLE,
                "The operation could not complete within the allowed time",
                request.getRequestURI()
        );
    }

    // Other Spring database exceptions
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ExceptionResponseDto> handleDataAccessException(
            DataAccessException exception,
            HttpServletRequest request
    ) {
        log.error("Database operation failed", exception);

        return generateExceptionResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "A database operation failed",
                request.getRequestURI()
        );
    }

    // Common response for Spring MVC exceptions
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        if (status.is5xxServerError()) {
            log.error("Spring MVC request processing failed", exception);
        }

        if (!(body instanceof ExceptionResponseDto)) {
            body = createExceptionResponse(
                    status,
                    getDefaultMessage(status),
                    getRequestURI(request)
            );
        }

        return super.handleExceptionInternal(
                exception,
                body,
                headers,
                status,
                request
        );
    }

    // Fallback for unexpected exceptions
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ExceptionResponseDto> handleUnexpectedExceptions(
            Exception exception,
            HttpServletRequest request
    ) {
        log.error("Unexpected server error", exception);

        return generateExceptionResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Unexpected server error",
                request.getRequestURI()
        );
    }

    // Common response generation
    private ResponseEntity<ExceptionResponseDto> generateExceptionResponse(
            HttpStatusCode status,
            String message,
            String requestURI
    ) {
        return ResponseEntity.status(status)
                .body(createExceptionResponse(
                        status,
                        message,
                        requestURI
                ));
    }

    private ExceptionResponseDto createExceptionResponse(
            HttpStatusCode status,
            String message,
            String requestURI
    ) {
        return ExceptionResponseFactory.create(
                status,
                message,
                requestURI
        );
    }

    private String getReasonPhrase(HttpStatusCode status) {
        return ExceptionResponseFactory.getReasonPhrase(status);
    }

    private String getRequestURI(WebRequest request) {
        if (request instanceof ServletWebRequest servletRequest) {
            return servletRequest.getRequest().getRequestURI();
        }

        return "";
    }

    private String getDefaultMessage(HttpStatusCode status) {
        return switch (status.value()) {

            case 400 -> "Invalid request";

            case 401 -> "Authentication is required";

            case 403 -> "Access denied";

            case 404 -> "Requested resource was not found";

            case 405 -> "HTTP method is not supported";

            case 406 -> "Requested response format is not supported";

            case 409 -> "Request conflicts with the current resource state";

            case 413 -> "Request size exceeds the allowed limit";

            case 415 -> "Request media type is not supported";

            case 429 -> "Too many requests";

            case 503 -> "Service is temporarily unavailable";

            default -> status.is5xxServerError()
                    ? "Unexpected server error"
                    : getReasonPhrase(status);
        };
    }
}