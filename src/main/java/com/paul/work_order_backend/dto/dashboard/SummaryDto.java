package com.paul.work_order_backend.dto.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"total", "byStatus", "byPriority", "bySource", "overdue", "cdQueue"})
public record SummaryDto(
        @Schema(minimum = "0")
        long total,
        @Schema(implementation = ByStatus.class)
        Map<String, Long> byStatus,
        @Schema(implementation = ByPriority.class)
        Map<String, Long> byPriority,
        @Schema(implementation = BySource.class)
        Map<String, Long> bySource,
        @Schema(minimum = "0")
        long overdue,
        @Schema(minimum = "0")
        long cdQueue
) {

    // Documentation only: the maps above always carry exactly these keys (SummaryQueryService)

    @Schema(name = "SummaryByStatus", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    record ByStatus(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long WAITING_CD,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long WAITING_FT,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long IN_PROGRESS,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long PAUSED,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long PENDING_APPROVAL,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long CLOSED,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long REJECTED_BY_CD
    ) {
    }

    @Schema(name = "SummaryByPriority", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    record ByPriority(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long P1,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long P2,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long P3,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long P4
    ) {
    }

    @Schema(name = "SummaryBySource", additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
    record BySource(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long ALARM,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long MANUAL,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, minimum = "0") long SCHEDULED
    ) {
    }
}
