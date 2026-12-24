package com.paul.work_order_backend.dto.history;

import com.paul.work_order_backend.entity.WoStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.List;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
        "ftUserId", "ticketId", "woCode", "title", "status", "assignedAt", "acceptedAt", "completedAt",
        "closedAt", "processingSeconds", "reworkCount", "rejectionReason", "attempts"})
public record HistoryRowDto(
        Long ftUserId,
        Long ticketId,
        String woCode,
        String title,
        WoStatus status,
        OffsetDateTime assignedAt,
        @Schema(nullable = true)
        OffsetDateTime acceptedAt,
        @Schema(nullable = true)
        OffsetDateTime completedAt,
        @Schema(nullable = true)
        OffsetDateTime closedAt,
        @Schema(minimum = "0", nullable = true)
        Long processingSeconds,
        @Schema(minimum = "0")
        long reworkCount,
        @Schema(nullable = true)
        String rejectionReason,
        List<HistoryAttemptDto> attempts
) {
}
