package com.paul.work_order_backend.integration.push;

import java.time.OffsetDateTime;

public record PushDeliveryRecord(
        String traceId,
        Long eventId,
        PushType type,
        Long ticketId,
        Long userId,
        Long deviceRowId,
        String deviceId,
        String bindingId,
        String mode,
        PushOutcome outcome,
        String errorCode,
        OffsetDateTime recordedAt
) {
}
