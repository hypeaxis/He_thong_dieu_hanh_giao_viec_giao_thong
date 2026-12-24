package com.paul.work_order_backend.dto.evidence;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.Map;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"objectKey", "putUrl", "headers", "expiresAt"})
public record UploadGrantDto(
        String objectKey,
        String putUrl,
        Map<String, String> headers,
        OffsetDateTime expiresAt
) {
}
