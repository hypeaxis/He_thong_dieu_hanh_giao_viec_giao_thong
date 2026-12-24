package com.paul.work_order_backend.dto.evidence;

import io.swagger.v3.oas.annotations.media.Schema;

/** Checked by EvidenceService after 404 and 409. */
@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record UploadFileSpec(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = {"image/jpeg", "image/png"})
        String contentType,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1", maximum = "5242880")
        Long sizeBytes
) {
}
