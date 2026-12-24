package com.paul.work_order_backend.service.ticket;

import com.paul.work_order_backend.entity.Priority;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class CreationKeyHasher {

    private static final DateTimeFormatter UTC_MICROS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'").withZone(ZoneOffset.UTC);

    private final ObjectMapper objectMapper;

    public CreationKeyHasher(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String hashManual(
            String title,
            String description,
            String targetObject,
            Priority priority,
            OffsetDateTime dueAt,
            Long ftUserId
    ) {
        Map<String, Object> canonical = new LinkedHashMap<>();
        canonical.put("title", title);
        canonical.put("description", description);
        canonical.put("targetObject", targetObject);
        canonical.put("priority", priority != null ? priority.name() : null);
        canonical.put("dueAt", dueAt != null
                ? UTC_MICROS.format(dueAt.withOffsetSameInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS))
                : null);
        canonical.put("ftUserId", ftUserId);
        return sha256Hex(objectMapper.writeValueAsString(canonical));
    }

    public String hashRunNow(Long scheduleId) {
        Map<String, Object> canonical = new LinkedHashMap<>();
        canonical.put("scheduleId", scheduleId);
        return sha256Hex(objectMapper.writeValueAsString(canonical));
    }

    public String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }
}
