package com.paul.work_order_backend.common;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record EmptyRequest() {
}
