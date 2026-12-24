package com.paul.work_order_backend.dto.schedule;

import com.paul.work_order_backend.entity.Priority;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
        "id", "title", "priority", "ftUserId", "ftName", "durationMinutes", "cronExpr", "isActive",
        "nextRunAt", "version"})
public record ScheduleDto(
        Long id,
        String title,
        Priority priority,
        Long ftUserId,
        String ftName,
        @Schema(minimum = "1", maximum = "525600")
        int durationMinutes,
        String cronExpr,
        boolean isActive,
        @Schema(nullable = true)
        OffsetDateTime nextRunAt,
        @Schema(minimum = "1")
        long version
) {
}
