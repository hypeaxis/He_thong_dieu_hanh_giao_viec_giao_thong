package com.paul.work_order_backend.dto.evidence;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/** Only structure and expectedVersion are checked here; the rest waits for 404 and 409 (05-STATE-MACHINE section 6). */
@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record UploadRequest(
        @NotNull(message = "Cần nhập expectedVersion.")
        @Min(value = 1, message = "expectedVersion phải lớn hơn hoặc bằng 1.")
        Long expectedVersion,

        @ArraySchema(arraySchema = @Schema(requiredMode = Schema.RequiredMode.REQUIRED), minItems = 1, maxItems = 5)
        List<UploadFileSpec> files
) {
}
