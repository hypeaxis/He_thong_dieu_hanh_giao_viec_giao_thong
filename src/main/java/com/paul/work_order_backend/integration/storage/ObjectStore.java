package com.paul.work_order_backend.integration.storage;

import java.time.Duration;

public interface ObjectStore {

    String presignPut(String objectKey, String contentType, Duration ttl);

    String presignGet(String objectKey, Duration ttl);

    byte[] readBounded(String objectKey, int maxBytes);

    void putObject(String objectKey, byte[] content, String contentType);

    long statSize(String objectKey);

    void deleteQuietly(String objectKey);
}
