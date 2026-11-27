package tech.raxit.gatekeeper.analytics.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tech.raxit.gatekeeper.analytics.controller.AnalyticsController;

@Slf4j
@RestControllerAdvice(assignableTypes = AnalyticsController.class)
public class AnalyticsExceptionHandler {

    @ExceptionHandler(InvalidAnalyticsQueryException.class)
    public ProblemDetail handleInvalidAnalyticsQuery(InvalidAnalyticsQueryException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                exception.getMessage()
        );

        problem.setTitle("Invalid analytics query");

        problem.setProperty(
                "code",
                "INVALID_ANALYTICS_QUERY"
        );

        return problem;
    }

    @ExceptionHandler(BindException.class)
    public ProblemDetail handleBindingException(BindException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "One or more analytics query parameters are invalid."
        );

        problem.setTitle("Invalid query parameters");

        problem.setProperty(
                "code",
                "INVALID_QUERY_PARAMETERS"
        );

        problem.setProperty(
                "invalidFields",
                exception.getBindingResult()
                        .getFieldErrors()
                        .stream()
                        .map(FieldError::getField)
                        .distinct()
                        .toList()
        );

        return problem;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "Invalid value for query parameter: "
                        + exception.getName()
        );

        problem.setTitle("Invalid query parameter");

        problem.setProperty(
                "code",
                "INVALID_QUERY_PARAMETER"
        );

        problem.setProperty(
                "parameter",
                exception.getName()
        );

        return problem;
    }

    @ExceptionHandler(QueryTimeoutException.class)
    public ProblemDetail handleQueryTimeout(QueryTimeoutException exception) {
        log.warn("Analytics query timed out", exception);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "The analytics query could not complete within the allowed time."
        );

        problem.setTitle("Analytics query timeout");

        problem.setProperty(
                "code",
                "ANALYTICS_QUERY_TIMEOUT"
        );

        return problem;
    }

    @ExceptionHandler(DataAccessException.class)
    public ProblemDetail handleDataAccessException(DataAccessException exception) {
        log.error("Analytics database operation failed", exception);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Unable to retrieve analytics data."
        );

        problem.setTitle("Analytics database error");

        problem.setProperty(
                "code",
                "ANALYTICS_DATABASE_ERROR"
        );

        return problem;
    }
}