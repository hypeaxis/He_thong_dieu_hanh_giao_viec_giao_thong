package com.paul.work_order_backend.dto.device;

import com.paul.work_order_backend.common.PresenceAwareString;
import com.paul.work_order_backend.entity.DevicePlatform;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigInteger;
import tools.jackson.databind.annotation.JsonDeserialize;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record RegisterDeviceRequest(
        @NotBlank(message = "Cần nhập deviceId.")
        @Size(min = 1, max = 128, message = "deviceId từ 1 đến 128 ký tự.")
        String deviceId,

        @NotBlank(message = "Cần nhập deviceName.")
        @Size(min = 1, max = 160, message = "deviceName từ 1 đến 160 ký tự.")
        String deviceName,

        @NotNull(message = "Cần chọn platform.")
        DevicePlatform platform,

        @JsonDeserialize(using = PresenceAwareString.RequiredNullable.class)
        @Size(min = 1, max = 1000, message = "pushToken bắt buộc có mặt, là null hoặc chuỗi 1 đến 1000 ký tự.")
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        String pushToken,

        @NotNull(message = "Cần nhập registrationSeq.")
        @Min(value = 1, message = "registrationSeq phải từ 1 đến 999999999999999.")
        @Max(value = 999_999_999_999_999L, message = "registrationSeq phải từ 1 đến 999999999999999.")
        // Wider than the limit, so a number beyond a long is still out of range (422), not unreadable (400)
        @Schema(implementation = Long.class)
        BigInteger registrationSeq
) {
    @Override
    public String toString() {
        return "RegisterDeviceRequest[deviceId=" + deviceId + ", platform=" + platform
                + ", registrationSeq=" + registrationSeq + "]";
    }
}
