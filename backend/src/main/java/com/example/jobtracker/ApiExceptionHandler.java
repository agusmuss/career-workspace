package com.example.jobtracker;

import java.util.LinkedHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(JobSearchExpiredException.class)
    public @Nullable ResponseEntity<Object> handleExpiredJobSearch(
            JobSearchExpiredException exception, WebRequest request) {
        ApiError body = error(HttpStatus.CONFLICT, exception.getMessage(), Map.of(), request);
        return handleExceptionInternal(exception, body, new HttpHeaders(), HttpStatus.CONFLICT, request);
    }

    @ExceptionHandler(InvalidJobSearchException.class)
    public @Nullable ResponseEntity<Object> handleInvalidJobSearch(
            InvalidJobSearchException exception, WebRequest request) {
        ApiError body = error(HttpStatus.BAD_REQUEST, exception.getMessage(),
                exception.fieldErrors(), request);
        return handleExceptionInternal(
                exception, body, new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(JobSourceException.class)
    public @Nullable ResponseEntity<Object> handleJobSource(
            JobSourceException exception, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        if (exception.retryAfterSeconds() > 0) {
            headers.set(HttpHeaders.RETRY_AFTER, Integer.toString(exception.retryAfterSeconds()));
        }
        ApiError body = error(exception.status(), exception.getMessage(), Map.of(), request);
        return handleExceptionInternal(exception, body, headers, exception.status(), request);
    }

    @ExceptionHandler(JobApplicationNotFoundException.class)
    public @Nullable ResponseEntity<Object> handleApplicationNotFound(
            JobApplicationNotFoundException exception, WebRequest request) {

        ApiError body = error(
                HttpStatus.NOT_FOUND, exception.getMessage(), Map.of(), request
        );
        return handleExceptionInternal(
                exception, body, new HttpHeaders(), HttpStatus.NOT_FOUND, request
        );
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {

        Map<String, String> fieldErrors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(fieldError ->
                fieldErrors.putIfAbsent(
                        fieldError.getField(),
                        fieldError.getDefaultMessage() != null
                                ? fieldError.getDefaultMessage() : "Invalid value."
                )
        );

        ApiError body = error(
                status, "Please check the application details.", fieldErrors, request
        );
        return handleExceptionInternal(exception, body, headers, status, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {

        ApiError body = error(
                status,
                "Request body contains invalid JSON or invalid field values.",
                Map.of(), request
        );
        return handleExceptionInternal(exception, body, headers, status, request);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {

        String field = exception instanceof MethodArgumentTypeMismatchException mismatch
                ? mismatch.getName() : "request";
        boolean invalidId = field.equals("id") && exception.getRequiredType() == Long.class;
        String message = invalidId
                ? "Application ID must be a whole number."
                : "A request parameter has an invalid value.";
        String fieldMessage = invalidId ? "Must be a whole number." : "Invalid value.";

        ApiError body = error(status, message, Map.of(field, fieldMessage), request);
        return handleExceptionInternal(exception, body, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            @Nullable Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {

        ApiError response = body instanceof ApiError apiError
                ? apiError : error(status, defaultMessage(status), Map.of(), request);

        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_JSON);
        return new ResponseEntity<>(response, responseHeaders, status);
    }

    private ApiError error(
            HttpStatusCode status, String message,
            Map<String, String> fieldErrors, WebRequest request) {

        String path = request instanceof ServletWebRequest servletRequest
                ? servletRequest.getRequest().getRequestURI() : "";
        return new ApiError(status.value(), message, path, fieldErrors);
    }

    private String defaultMessage(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "The request is invalid.";
            case 404 -> "Endpoint not found.";
            case 500 -> "An unexpected server error occurred.";
            default -> {
                HttpStatus knownStatus = HttpStatus.resolve(status.value());
                yield knownStatus != null ? knownStatus.getReasonPhrase() : "Request failed.";
            }
        };
    }
}
