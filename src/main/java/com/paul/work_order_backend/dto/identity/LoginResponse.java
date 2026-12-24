package com.paul.work_order_backend.dto.identity;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"accessToken", "expiresAt", "user"})
public record LoginResponse(
        String accessToken,
        OffsetDateTime expiresAt,
        UserDto user
) {
    @Override
    public String toString() {
        return "LoginResponse[expiresAt=" + expiresAt + ", user=" + user + "]";
    }
}
