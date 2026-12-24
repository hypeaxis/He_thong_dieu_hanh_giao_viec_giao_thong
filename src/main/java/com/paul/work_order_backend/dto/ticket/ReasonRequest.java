package com.paul.work_order_backend.dto.ticket;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Only structure and expectedVersion are checked here; the rest waits for 404 and 409 (05-STATE-MACHINE section 6). */
@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record ReasonRequest(
        @NotNull(message = "Cần nhập expectedVersion.")
        @Min(value = 1, message = "expectedVersion phải lớn hơn hoặc bằng 1.")
        Long expectedVersion,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 500)
        String reason
) {
}
