package com.paul.work_order_backend.dto.ticket;

import com.paul.work_order_backend.entity.WoStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"ticketId", "version", "status"})
public record ReturnReceipt(
        Long ticketId,
        @Schema(minimum = "1")
        long version,
        @Schema(implementation = String.class, allowableValues = "WAITING_CD")
        WoStatus status
) {
}
