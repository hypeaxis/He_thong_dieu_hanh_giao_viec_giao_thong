package com.paul.work_order_backend.common;

import java.util.List;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorCode code;
    private final List<FieldErrorDto> fieldErrors;
    private final Long currentVersion;

    public ApiException(HttpStatus status, ErrorCode code, String message) {
        this(status, code, message, List.of(), null);
    }

    public ApiException(HttpStatus status, ErrorCode code, String message, List<FieldErrorDto> fieldErrors) {
        this(status, code, message, fieldErrors, null);
    }

    public ApiException(HttpStatus status, ErrorCode code, String message, Long currentVersion) {
        this(status, code, message, List.of(), currentVersion);
    }

    public ApiException(
            HttpStatus status,
            ErrorCode code,
            String message,
            List<FieldErrorDto> fieldErrors,
            Long currentVersion
    ) {
        super(message);
        this.status = status;
        this.code = code;
        this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
        this.currentVersion = currentVersion;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public ErrorCode getCode() {
        return code;
    }

    public List<FieldErrorDto> getFieldErrors() {
        return fieldErrors;
    }

    public Long getCurrentVersion() {
        return currentVersion;
    }

    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.BAD_REQUEST, message);
    }

    public static ApiException unauthenticated(String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, message);
    }

    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, message);
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, message);
    }

    public static ApiException versionConflict(String message, Long currentVersion) {
        return new ApiException(HttpStatus.CONFLICT, ErrorCode.VERSION_CONFLICT, message, currentVersion);
    }

    public static ApiException invalidState(String message) {
        return new ApiException(HttpStatus.CONFLICT, ErrorCode.INVALID_STATE, message);
    }

    public static ApiException validation(String field, String message) {
        return new ApiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                ErrorCode.VALIDATION_ERROR,
                message,
                List.of(new FieldErrorDto(field, message))
        );
    }

    public static ApiException validation(ErrorCode code, String field, String message) {
        return new ApiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                code,
                message,
                List.of(new FieldErrorDto(field, message))
        );
    }

    public static ApiException validation(List<String> fields, String message) {
        return new ApiException(
                HttpStatus.UNPROCESSABLE_ENTITY,
                ErrorCode.VALIDATION_ERROR,
                message,
                fields.stream().map(f -> new FieldErrorDto(f, message)).toList()
        );
    }

    public static ApiException conflict(ErrorCode code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    public static ApiException serviceUnavailable(ErrorCode code, String message) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, code, message);
    }
}
