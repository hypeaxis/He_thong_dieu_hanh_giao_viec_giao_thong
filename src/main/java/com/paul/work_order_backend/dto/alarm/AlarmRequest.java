package com.paul.work_order_backend.dto.alarm;

import com.paul.work_order_backend.entity.AlarmSeverity;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record AlarmRequest(
        @NotBlank(message = "Cần nhập sourceSystem.")
        @Size(min = 1, max = 40, message = "sourceSystem từ 1 đến 40 ký tự.")
        String sourceSystem,

        @NotBlank(message = "Cần nhập externalTicketId.")
        @Size(min = 1, max = 128, message = "externalTicketId từ 1 đến 128 ký tự.")
        String externalTicketId,

        @NotBlank(message = "Cần nhập externalAlarmId.")
        @Size(min = 1, max = 128, message = "externalAlarmId từ 1 đến 128 ký tự.")
        String externalAlarmId,

        @NotBlank(message = "Cần nhập alarmCode.")
        @Size(min = 1, max = 80, message = "alarmCode từ 1 đến 80 ký tự.")
        String alarmCode,

        @NotBlank(message = "Cần nhập targetObject.")
        @Size(min = 1, max = 160, message = "targetObject từ 1 đến 160 ký tự.")
        String targetObject,

        @NotNull(message = "Cần chọn severity.")
        AlarmSeverity severity,

        @NotBlank(message = "Cần nhập title.")
        @Size(min = 1, max = 200, message = "title từ 1 đến 200 ký tự.")
        String title
) {
}
