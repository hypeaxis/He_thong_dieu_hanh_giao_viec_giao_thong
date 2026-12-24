package com.paul.work_order_backend.common;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.exc.InvalidFormatException;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiError> handleApiException(ApiException ex, HttpServletRequest request) {
        ApiError body = new ApiError(
                ex.getCode().name(),
                ex.getMessage(),
                ex.getFieldErrors(),
                ex.getCurrentVersion(),
                TraceIdFilter.currentTraceId(request)
        );
        return ResponseEntity.status(ex.getStatus()).body(body);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<FieldErrorDto> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(this::toFieldError)
                .toList();
        ApiError body = new ApiError(
                ErrorCode.VALIDATION_ERROR.name(),
                "Dữ liệu không hợp lệ.",
                errors,
                null,
                TraceIdFilter.currentTraceId(request)
        );
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(body);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        List<FieldErrorDto> errors = ex.getConstraintViolations().stream()
                .map(v -> new FieldErrorDto(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        ApiError body = new ApiError(
                ErrorCode.BAD_REQUEST.name(),
                "Tham số truy vấn không hợp lệ.",
                errors,
                null,
                TraceIdFilter.currentTraceId(request)
        );
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    /** A JSON string outside an enum is a business value error (422); every other unreadable body is 400. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException ex, HttpServletRequest request) {
        if (ex.getCause() instanceof InvalidFormatException bad
                && bad.getTargetType() != null
                && bad.getTargetType().isEnum()
                && bad.getValue() instanceof String) {
            String field = bad.getPath().stream()
                    .map(ref -> ref.getPropertyName() != null ? ref.getPropertyName() : "[" + ref.getIndex() + "]")
                    .collect(Collectors.joining("."))
                    .replace(".[", "[");
            return handleApiException(ApiException.validation(field, "Giá trị nằm ngoài danh sách cho phép."), request);
        }
        return handleBadRequest(ex, request);
    }

    @ExceptionHandler({
            HttpMediaTypeNotSupportedException.class,
            HttpMediaTypeNotAcceptableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            MissingRequestHeaderException.class,
            HttpRequestMethodNotSupportedException.class
    })
    public ResponseEntity<ApiError> handleBadRequest(Exception ex, HttpServletRequest request) {
        ApiError body = new ApiError(
                ErrorCode.BAD_REQUEST.name(),
                "Yêu cầu sai cú pháp, kiểu dữ liệu, trường thừa hoặc thiếu tham số bắt buộc.",
                List.of(),
                null,
                TraceIdFilter.currentTraceId(request)
        );
        // Explicit type: the Accept header itself may be what was wrong
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuth(AuthenticationException ex, HttpServletRequest request) {
        ApiError body = new ApiError(
                ErrorCode.UNAUTHENTICATED.name(),
                "Chưa xác thực hoặc phiên đăng nhập không hợp lệ.",
                List.of(),
                null,
                TraceIdFilter.currentTraceId(request)
        );
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        ApiError body = new ApiError(
                ErrorCode.FORBIDDEN.name(),
                "Không có quyền thực hiện thao tác này.",
                List.of(),
                null,
                TraceIdFilter.currentTraceId(request)
        );
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NoResourceFoundException ex, HttpServletRequest request) {
        ApiError body = new ApiError(
                ErrorCode.NOT_FOUND.name(),
                "Không tìm thấy tài nguyên.",
                List.of(),
                null,
                TraceIdFilter.currentTraceId(request)
        );
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
    }

    @ExceptionHandler({
            PessimisticLockingFailureException.class,
            CannotAcquireLockException.class,
            DeadlockLoserDataAccessException.class,
            LockTimeoutException.class,
            PessimisticLockException.class
    })
    public ResponseEntity<ApiError> handleLockBusy(Exception ex, HttpServletRequest request) {
        String traceId = TraceIdFilter.currentTraceId(request);
        log.warn("Database lock timeout or deadlock [traceId={}]: {}", traceId, ex.getClass().getSimpleName());
        ApiError body = new ApiError(
                ErrorCode.WRITE_BUSY.name(),
                "Hệ thống đang bận xử lý bản ghi, vui lòng kiểm tra lại kết quả trước khi thử lại.",
                List.of(),
                null,
                traceId
        );
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        String traceId = TraceIdFilter.currentTraceId(request);
        log.error("Unhandled internal error [traceId={}]", traceId, ex);
        ApiError body = new ApiError(
                ErrorCode.INTERNAL_ERROR.name(),
                "Đã xảy ra lỗi nội bộ ngoài dự kiến.",
                List.of(),
                null,
                traceId
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    private FieldErrorDto toFieldError(FieldError err) {
        String msg = err.getDefaultMessage() != null ? err.getDefaultMessage() : "Giá trị không hợp lệ";
        return new FieldErrorDto(err.getField(), msg);
    }
}
