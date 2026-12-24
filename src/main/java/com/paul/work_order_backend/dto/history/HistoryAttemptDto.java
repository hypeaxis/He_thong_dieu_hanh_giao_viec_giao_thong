package com.paul.work_order_backend.dto.history;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
        "assignmentNo", "assignedAt", "acceptedAt", "completedAt", "processingSeconds", "rejectedAt",
        "rejectionReason", "reworkedAt", "reworkReason"})
public record HistoryAttemptDto(
        @Schema(minimum = "1")
        long assignmentNo,
        OffsetDateTime assignedAt,
        @Schema(nullable = true)
        OffsetDateTime acceptedAt,
        @Schema(nullable = true)
        OffsetDateTime completedAt,
        @Schema(minimum = "0", nullable = true)
        Long processingSeconds,
        @Schema(nullable = true)
        OffsetDateTime rejectedAt,
        @Schema(nullable = true)
        String rejectionReason,
        @Schema(nullable = true)
        OffsetDateTime reworkedAt,
        @Schema(nullable = true)
        String reworkReason
) {
}
