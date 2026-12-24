package com.paul.work_order_backend.dto.ticket;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record VersionRequest(
        @NotNull(message = "Cần nhập expectedVersion.")
        @Min(value = 1, message = "expectedVersion phải lớn hơn hoặc bằng 1.")
        Long expectedVersion
) {
}
