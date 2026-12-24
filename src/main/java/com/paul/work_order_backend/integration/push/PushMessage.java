package com.paul.work_order_backend.integration.push;

import java.util.Map;

public record PushMessage(
        String traceId,
        Long eventId,
        PushType type,
        Long ticketId,
        Long userId,
        Long deviceRowId,
        String deviceId,
        String bindingId,
        String pushToken,
        String title,
        String body,
        Map<String, String> data
) {
    @Override
    public String toString() {
        return "PushMessage[traceId=" + traceId + ", eventId=" + eventId + ", type=" + type
                + ", ticketId=" + ticketId + ", userId=" + userId + ", deviceRowId=" + deviceRowId + "]";
    }
}
