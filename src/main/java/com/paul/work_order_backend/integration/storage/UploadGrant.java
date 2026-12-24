package com.paul.work_order_backend.integration.storage;

import java.time.OffsetDateTime;

public record UploadGrant(
        Long ticketId,
        long assignmentNo,
        Long ftUserId,
        String objectKey,
        String contentType,
        long sizeBytes,
        OffsetDateTime expiresAt
) {
}
