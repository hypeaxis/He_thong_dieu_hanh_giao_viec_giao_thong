package com.paul.work_order_backend.dto.device;

import com.paul.work_order_backend.entity.DevicePlatform;
import com.paul.work_order_backend.entity.UserDevice;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
        "id", "userId", "deviceId", "deviceName", "platform", "isActive", "hasPushToken", "lastSeenAt"})
public record DeviceDto(
        Long id,
        Long userId,
        String deviceId,
        String deviceName,
        DevicePlatform platform,
        boolean isActive,
        boolean hasPushToken,
        OffsetDateTime lastSeenAt
) {
    public static DeviceDto from(UserDevice d) {
        return new DeviceDto(
                d.getId(),
                d.getUserId(),
                d.getDeviceId(),
                d.getDeviceName(),
                d.getPlatform(),
                Boolean.TRUE.equals(d.getActive()),
                d.getPushToken() != null && !d.getPushToken().isEmpty(),
                d.getLastSeenAt()
        );
    }
}
