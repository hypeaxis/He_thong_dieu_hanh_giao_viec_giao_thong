package com.paul.work_order_backend.dto.schedule;

import com.paul.work_order_backend.entity.Priority;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record NewScheduleRequest(
        @NotBlank(message = "Cần nhập tiêu đề lịch.")
        @Size(min = 1, max = 200, message = "Tiêu đề từ 1 đến 200 ký tự.")
        String title,

        @NotNull(message = "Cần chọn mức ưu tiên.")
        Priority priority,

        @NotNull(message = "Cần chọn FT.")
        @Min(value = 1, message = "ftUserId phải là số nguyên dương.")
        Long ftUserId,

        @NotNull(message = "Cần nhập thời lượng.")
        @Min(value = 1, message = "durationMinutes phải từ 1 đến 525600.")
        @Max(value = 525600, message = "durationMinutes phải từ 1 đến 525600.")
        Integer durationMinutes,

        @NotBlank(message = "Cần nhập cronExpr.")
        @Size(min = 1, max = 120, message = "cronExpr tối đa 120 ký tự.")
        String cronExpr,

        @NotNull(message = "Cần chọn trạng thái isActive.")
        Boolean isActive
) {
}
