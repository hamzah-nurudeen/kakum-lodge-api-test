package com.kakum.lodge.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.kakum.lodge.dto.DateRange;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.ConflictException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.exception.UnprocessableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * The error body for every 4xx. {@code conflicts} appears only on a 409 for overlapping dates;
     * it is left out of the JSON otherwise, so existing error responses keep their exact shape.
     */
    public record ApiError(Instant timestamp, int status, String error, String message, Map<String, String> fields,
                           @JsonInclude(JsonInclude.Include.NON_EMPTY) List<DateRange> conflicts) {}

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiError> notFound(NotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiError> badRequest(BadRequestException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiError> conflict(ConflictException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), Map.of(), ex.getConflicts());
    }

    @ExceptionHandler(UnprocessableException.class)
    public ResponseEntity<ApiError> unprocessable(UnprocessableException ex) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> invalid(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(f -> fields.put(f.getField(), f.getDefaultMessage()));
        return build(HttpStatus.BAD_REQUEST, "Invalid request", fields);
    }

    /** A required query parameter is missing, e.g. availability without {@code to}. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> missingParameter(MissingServletRequestParameterException ex) {
        return build(HttpStatus.BAD_REQUEST, "Invalid request", Map.of(ex.getParameterName(), "is required"));
    }

    /** A path or query value of the wrong type, e.g. {@code from=next-week} where a date is expected. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> wrongType(MethodArgumentTypeMismatchException ex) {
        String problem = ex.getRequiredType() == LocalDate.class ? "must be a date (YYYY-MM-DD)" : "has the wrong type";
        return build(HttpStatus.BAD_REQUEST, "Invalid request", Map.of(ex.getName(), problem));
    }

    /**
     * A body that isn't valid JSON, or a value Jackson can't read, such as {@code "checkIn":"next-week"}. Without
     * this the client got a 400 with an empty body; the parser's own message is not passed on, as it names Java types.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> unreadable(HttpMessageNotReadableException ex) {
        return build(HttpStatus.BAD_REQUEST,
                "The request body must be valid JSON, with dates as YYYY-MM-DD and numbers where numbers are expected",
                Map.of());
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, Map<String, String> fields) {
        return build(status, message, fields, List.of());
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, Map<String, String> fields,
                                           List<DateRange> conflicts) {
        ApiError body = new ApiError(Instant.now(), status.value(), status.getReasonPhrase(),
                message, fields, conflicts);
        return ResponseEntity.status(status).body(body);
    }
}
