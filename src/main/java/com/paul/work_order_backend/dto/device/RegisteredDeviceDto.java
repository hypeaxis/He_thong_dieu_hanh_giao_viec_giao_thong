package com.paul.work_order_backend.dto.device;

import com.paul.work_order_backend.entity.DevicePlatform;
import com.paul.work_order_backend.entity.UserDevice;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
        "id", "userId", "deviceId", "deviceName", "platform", "isActive", "hasPushToken", "lastSeenAt",
        "bindingId"})
public record RegisteredDeviceDto(
        Long id,
        Long userId,
        String deviceId,
        String deviceName,
        DevicePlatform platform,
        boolean isActive,
        boolean hasPushToken,
        OffsetDateTime lastSeenAt,
        String bindingId
) {
    public static RegisteredDeviceDto from(UserDevice d) {
        return new RegisteredDeviceDto(
                d.getId(),
                d.getUserId(),
                d.getDeviceId(),
                d.getDeviceName(),
                d.getPlatform(),
                Boolean.TRUE.equals(d.getActive()),
                d.getPushToken() != null && !d.getPushToken().isEmpty(),
                d.getLastSeenAt(),
                d.getBindingId()
        );
    }
}
