package com.paul.work_order_backend.common;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"field", "message"})
public record FieldErrorDto(String field, String message) {
}
