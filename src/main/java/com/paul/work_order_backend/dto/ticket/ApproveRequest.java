package com.paul.work_order_backend.dto.ticket;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Only structure and expectedVersion are checked here; the rest waits for 404 and 409 (05-STATE-MACHINE section 6). */
public record ApproveRequest(
        @NotNull(message = "Cần nhập expectedVersion.")
        @Min(value = 1, message = "expectedVersion phải lớn hơn hoặc bằng 1.")
        Long expectedVersion,

        String decision,

        String reason,

        Long ftUserId
) {

    /** ok with extra data is a structure error: failing while the JSON is read gives 400 before any other check. */
    public ApproveRequest {
        if (decision != null && "ok".equals(decision.trim()) && (reason != null || ftUserId != null)) {
            throw new IllegalArgumentException("decision=ok does not accept reason or ftUserId");
        }
    }

    /** Documentation only: the body when decision is ok. The service reads ApproveRequest. */
    @Schema(name = "ApproveOkRequest", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record Ok(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1")
            Long expectedVersion,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = "ok")
            String decision
    ) {
    }

    /** Documentation only: the body when decision is not_ok. The service reads ApproveRequest. */
    @Schema(name = "ApproveNotOkRequest", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    public record NotOk(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1")
            Long expectedVersion,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, allowableValues = "not_ok")
            String decision,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minLength = 1, maxLength = 500)
            String reason,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "1")
            Long ftUserId
    ) {
    }
}
