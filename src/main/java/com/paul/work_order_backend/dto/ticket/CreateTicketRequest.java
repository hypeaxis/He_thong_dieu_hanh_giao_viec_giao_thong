package com.paul.work_order_backend.dto.ticket;

import com.paul.work_order_backend.entity.Priority;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record CreateTicketRequest(
        @NotBlank(message = "Cần nhập tiêu đề.")
        @Size(min = 1, max = 200, message = "Tiêu đề từ 1 đến 200 ký tự.")
        String title,

        @Size(max = 2000, message = "Mô tả tối đa 2000 ký tự.")
        @Schema(nullable = true)
        String description,

        @Size(max = 160, message = "Đối tượng tối đa 160 ký tự.")
        @Schema(nullable = true)
        String targetObject,

        @NotNull(message = "Cần chọn mức ưu tiên.")
        Priority priority,

        @NotNull(message = "Cần nhập hạn hoàn thành.")
        OffsetDateTime dueAt,

        @Min(value = 1, message = "ftUserId phải là số nguyên dương.")
        @Schema(nullable = true)
        Long ftUserId
) {
}
