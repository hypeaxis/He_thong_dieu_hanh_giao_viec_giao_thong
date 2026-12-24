package com.paul.work_order_backend.integration.storage;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class UploadGrantStore {

    private static final String KEY_PREFIX = "wo:upload:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public UploadGrantStore(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public void save(String uuid, UploadGrant grant, Duration ttl) {
        try {
            String json = objectMapper.writeValueAsString(grant);
            redisTemplate.opsForValue().set(KEY_PREFIX + uuid, json, ttl);
        } catch (Exception ex) {
            throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE,
                    "Không thể lưu phiếu tải ảnh tạm vào Redis.");
        }
    }

    public Optional<UploadGrant> find(String uuid) {
        try {
            String json = redisTemplate.opsForValue().get(KEY_PREFIX + uuid);
            if (json == null || json.isBlank()) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(json, UploadGrant.class));
        } catch (Exception ex) {
            throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE,
                    "Không thể kiểm tra phiếu tải ảnh tạm từ Redis.");
        }
    }

    public void deleteQuietly(String uuid) {
        try {
            redisTemplate.delete(KEY_PREFIX + uuid);
        } catch (Exception ignored) {
            // Best-effort cleanup
        }
    }
}
