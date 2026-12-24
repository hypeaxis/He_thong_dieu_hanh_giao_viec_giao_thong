package com.paul.work_order_backend.dto.evidence;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"uploads"})
public record UploadBatch(List<UploadGrantDto> uploads) {
}
