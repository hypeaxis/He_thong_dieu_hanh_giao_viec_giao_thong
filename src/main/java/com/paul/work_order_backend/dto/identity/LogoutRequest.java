package com.paul.work_order_backend.dto.identity;

import com.paul.work_order_backend.common.PresenceAwareString;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.annotation.JsonDeserialize;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record LogoutRequest(
        @JsonDeserialize(using = PresenceAwareString.OptionalNonNull.class)
        @Schema(minLength = 1, maxLength = 128)
        String deviceId,

        @JsonDeserialize(using = PresenceAwareString.OptionalNonNull.class)
        @Schema(minLength = 1, maxLength = 64)
        String bindingId
) {
}
