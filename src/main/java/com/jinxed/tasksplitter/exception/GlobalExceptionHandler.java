package com.jinxed.tasksplitter.exception;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Turns every exception into an RFC 9457 problem response with a plain message in {@code detail} and
 * an {@link ErrorCode} in {@code code}. Validation problems also list the fields in {@code errors}.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String CODE = "code";
    private static final String ERRORS = "errors";

    // ---------------------------------------------------------------
    // The app's own exceptions
    // ---------------------------------------------------------------

    @ExceptionHandler
    ProblemDetail handle(ResourceNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(BusinessRuleException e) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, ErrorCode.BUSINESS_RULE, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(ConfirmationRequiredException e) {
        return problem(HttpStatus.CONFLICT, ErrorCode.CONFIRMATION_REQUIRED, e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handle(StaleDataException e) {
        return problem(HttpStatus.CONFLICT, ErrorCode.STALE_DATA, e.getMessage());
    }

    // ---------------------------------------------------------------
    // Database
    // ---------------------------------------------------------------

    /** Two requests changed the same record at the same moment. */
    @ExceptionHandler
    ProblemDetail handle(OptimisticLockingFailureException e) {
        return problem(HttpStatus.CONFLICT, ErrorCode.STALE_DATA,
                "The record was changed by another request. Reload and try again.");
    }

    @ExceptionHandler
    ProblemDetail handle(DataIntegrityViolationException e) {
        log.warn("Database constraint violated", e);
        return problem(HttpStatus.CONFLICT, ErrorCode.CONFLICT, "The change conflicts with data that is already stored.");
    }

    // ---------------------------------------------------------------
    // Validation
    // ---------------------------------------------------------------

    /** Invalid request bodies and query parameters. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldProblem> errors = e.getAllErrors()
                .stream()
                .map(GlobalExceptionHandler::toFieldProblem)
                .sorted(Comparator.comparing(FieldProblem::field))
                .toList();
        return handleExceptionInternal(e, validationProblem(errors), headers, status, request);
    }

    /** Raised by the services, for callers that skipped the checks in the controllers. */
    @ExceptionHandler
    ProblemDetail handle(ConstraintViolationException e) {
        return validationProblem(e.getConstraintViolations()
                .stream()
                .map(violation -> new FieldProblem(fieldPath(violation), violation.getMessage()))
                .sorted(Comparator.comparing(FieldProblem::field))
                .toList());
    }

    // ---------------------------------------------------------------
    // Everything else
    // ---------------------------------------------------------------

    /** Broken JSON, or a value of the wrong type. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return handleExceptionInternal(e, problem(HttpStatus.BAD_REQUEST, ErrorCode.BAD_REQUEST, unreadable(e)),
                headers, status, request);
    }

    /** Adds the code to the problems that Spring itself describes, such as an unsupported method. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception e, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(e, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey(CODE))) {
            problem.setProperty(CODE, codeFor(status));
        }
        return response;
    }

    /** The details go to the log only, because they mean nothing to the user. */
    @ExceptionHandler
    ProblemDetail handle(Exception e) {
        log.error("Unexpected error", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR, "Something went wrong on the server.");
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    private static ProblemDetail problem(HttpStatus status, ErrorCode code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty(CODE, code);
        return problem;
    }

    private static ProblemDetail validationProblem(List<FieldProblem> errors) {
        String detail = errors.stream()
                .map(error -> error.field() + " " + error.message())
                .collect(Collectors.joining("; "));
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, detail);
        problem.setProperty(ERRORS, errors);
        return problem;
    }

    private static ErrorCode codeFor(HttpStatusCode status) {
        if (status.is5xxServerError()) {
            return ErrorCode.INTERNAL_ERROR;
        }
        return switch (status.value()) {
            case 400 -> ErrorCode.BAD_REQUEST;
            case 404 -> ErrorCode.NOT_FOUND;
            default -> ErrorCode.REQUEST_NOT_SUPPORTED;
        };
    }

    private static FieldProblem toFieldProblem(ObjectError error) {
        if (error instanceof FieldError field) {
            // The default text of a failed conversion names Java classes.
            String message = field.isBindingFailure()
                    ? "has an invalid value \"" + field.getRejectedValue() + "\""
                    : field.getDefaultMessage();
            return new FieldProblem(field.getField(), message);
        }
        return new FieldProblem(error.getObjectName(), error.getDefaultMessage());
    }

    /** Leaves out the method and parameter names that lead the path of a service parameter. */
    private static String fieldPath(ConstraintViolation<?> violation) {
        StringBuilder path = new StringBuilder();
        String parameter = "";
        for (Path.Node node : violation.getPropertyPath()) {
            if (node.getKind() == ElementKind.PARAMETER) {
                parameter = node.getName();
            } else if (node.getKind() != ElementKind.METHOD) {
                path.append(path.isEmpty() ? "" : ".").append(node);
            }
        }
        return path.isEmpty() ? parameter : path.toString();
    }

    private static String unreadable(HttpMessageNotReadableException e) {
        if (!(e.getCause() instanceof MismatchedInputException mismatch)) {
            return "The request body is missing or is not valid JSON";
        }
        String field = fieldPath(mismatch.getPath());
        String message = field.isEmpty()
                ? "The request body does not have the expected structure"
                : field + " is missing or has a value of the wrong type or format";
        Class<?> type = mismatch.getTargetType();
        if (type != null && type.isEnum()) {
            message += ". Allowed values: " + Arrays.stream(type.getEnumConstants())
                    .map(Object::toString)
                    .collect(Collectors.joining(", "));
        }
        return message;
    }

    private static String fieldPath(List<JacksonException.Reference> references) {
        StringBuilder path = new StringBuilder();
        for (JacksonException.Reference reference : references) {
            if (reference.getPropertyName() == null) {
                path.append('[').append(reference.getIndex()).append(']');
            } else {
                path.append(path.isEmpty() ? "" : ".").append(reference.getPropertyName());
            }
        }
        return path.toString();
    }
}
