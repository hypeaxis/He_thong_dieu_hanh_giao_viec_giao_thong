package com.paul.work_order_backend.integration.push;

import com.paul.work_order_backend.entity.Priority;

public record PushIntent(
        Long eventId,
        Long ticketId,
        String woCode,
        long assignmentNo,
        Long ftUserId,
        PushType type,
        Priority priority,
        String title,
        String traceId
) {
}
