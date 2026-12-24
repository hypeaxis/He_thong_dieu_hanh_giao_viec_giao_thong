package com.paul.work_order_backend.dto.device;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"mode", "result", "deviceId"})
public record TestPushResult(
        @Schema(allowableValues = {"MOCK", "FCM"})
        String mode,
        @Schema(allowableValues = {"RECORDED", "QUEUED"})
        String result,
        String deviceId
) {
}
