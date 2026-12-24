package com.paul.work_order_backend.common;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"code", "message", "fieldErrors", "currentVersion", "traceId"})
public record ApiError(
        @Schema(implementation = ErrorCode.class)
        String code,
        String message,
        List<FieldErrorDto> fieldErrors,
        @Schema(nullable = true)
        Long currentVersion,
        String traceId
) {
    public ApiError {
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }
}
