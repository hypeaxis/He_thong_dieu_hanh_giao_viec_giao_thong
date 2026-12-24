package com.paul.work_order_backend.dto.ticket;

import com.paul.work_order_backend.entity.Priority;
import com.paul.work_order_backend.entity.WoSource;
import com.paul.work_order_backend.entity.WoStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
        "ticketId", "woCode", "source", "sourceSystem", "externalTicketId", "scheduleId", "scheduledAt",
        "title", "description", "targetObject", "priority", "status", "cdUserId", "ftUserId", "ftName",
        "assignmentNo", "version", "lastReworkReason", "dueAt", "createdAt", "closedAt"})
public record WoDto(
        Long ticketId,
        String woCode,
        WoSource source,
        @Schema(nullable = true)
        String sourceSystem,
        @Schema(nullable = true)
        String externalTicketId,
        @Schema(nullable = true)
        Long scheduleId,
        @Schema(nullable = true)
        OffsetDateTime scheduledAt,
        String title,
        @Schema(nullable = true)
        String description,
        @Schema(nullable = true)
        String targetObject,
        Priority priority,
        WoStatus status,
        @Schema(nullable = true)
        Long cdUserId,
        @Schema(nullable = true)
        Long ftUserId,
        @Schema(nullable = true)
        String ftName,
        @Schema(minimum = "0")
        long assignmentNo,
        @Schema(minimum = "1")
        long version,
        @Schema(nullable = true)
        String lastReworkReason,
        @Schema(nullable = true)
        OffsetDateTime dueAt,
        OffsetDateTime createdAt,
        @Schema(nullable = true)
        OffsetDateTime closedAt
) {
}
