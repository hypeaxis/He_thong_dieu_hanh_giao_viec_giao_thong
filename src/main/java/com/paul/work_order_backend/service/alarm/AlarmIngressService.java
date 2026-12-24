package com.paul.work_order_backend.service.alarm;

import com.paul.work_order_backend.dto.alarm.AlarmRequest;
import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.config.AppProperties;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.service.ticket.CreationKeyHasher;
import com.paul.work_order_backend.service.ticket.TicketCommandService;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class AlarmIngressService {

    private static final Logger log = LoggerFactory.getLogger(AlarmIngressService.class);

    private final AlarmTxService alarmTxService;
    private final StringRedisTemplate redisTemplate;
    private final CreationKeyHasher keyHasher;
    private final ObjectMapper objectMapper;
    private final AppProperties properties;

    public AlarmIngressService(
            AlarmTxService alarmTxService,
            StringRedisTemplate redisTemplate,
            CreationKeyHasher keyHasher,
            ObjectMapper objectMapper,
            AppProperties properties
    ) {
        this.alarmTxService = alarmTxService;
        this.redisTemplate = redisTemplate;
        this.keyHasher = keyHasher;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public AlarmTxService.IngestResult receiveAlarm(ActorPrincipal actor, AlarmRequest request, String traceId) {
        if (!properties.getAlarm().isDemoEnabled()) {
            throw ApiException.forbidden("Endpoint mô phỏng cảnh báo N01 không được bật ở môi trường này.");
        }

        String sourceSystem = RequestValidation.trimToNull(request.sourceSystem());
        String externalTicketId = RequestValidation.trimToNull(request.externalTicketId());
        String externalAlarmId = RequestValidation.trimToNull(request.externalAlarmId());
        String alarmCode = RequestValidation.trimToNull(request.alarmCode());
        String targetObject = RequestValidation.trimToNull(request.targetObject());
        String title = RequestValidation.trimToNull(request.title());

        // Upper case first: it can be longer (one sharp s becomes SS)
        sourceSystem = sourceSystem == null ? null : sourceSystem.toUpperCase(Locale.ROOT);
        if (sourceSystem == null || sourceSystem.length() > 40) {
            throw ApiException.validation("sourceSystem", "sourceSystem phải từ 1 đến 40 ký tự.");
        }
        if (externalTicketId == null || externalTicketId.length() > 128) {
            throw ApiException.validation("externalTicketId", "externalTicketId phải từ 1 đến 128 ký tự.");
        }
        if (externalAlarmId == null || externalAlarmId.length() > 128) {
            throw ApiException.validation("externalAlarmId", "externalAlarmId phải từ 1 đến 128 ký tự.");
        }
        if (alarmCode == null || alarmCode.length() > 80) {
            throw ApiException.validation("alarmCode", "alarmCode phải từ 1 đến 80 ký tự.");
        }
        if (targetObject == null || targetObject.length() > 160) {
            throw ApiException.validation("targetObject", "targetObject phải từ 1 đến 160 ký tự.");
        }
        if (title == null || title.length() > 200) {
            throw ApiException.validation("title", "title phải từ 1 đến 200 ký tự.");
        }

        Map<String, Object> sanitizedPayload = new LinkedHashMap<>();
        sanitizedPayload.put("sourceSystem", sourceSystem);
        sanitizedPayload.put("externalTicketId", externalTicketId);
        sanitizedPayload.put("externalAlarmId", externalAlarmId);
        sanitizedPayload.put("alarmCode", alarmCode);
        sanitizedPayload.put("targetObject", targetObject);
        sanitizedPayload.put("severity", request.severity().name());
        sanitizedPayload.put("title", title);
        String rawPayloadJson = objectMapper.writeValueAsString(sanitizedPayload);

        AlarmTxService.NormalizedAlarm cmd = new AlarmTxService.NormalizedAlarm(
                sourceSystem, externalTicketId, externalAlarmId, alarmCode,
                targetObject, request.severity(), title, rawPayloadJson);

        // Best-effort fast Redis lock; Oracle remains the source of truth
        tryAcquireRedisAdvisoryLock(sourceSystem, externalTicketId);

        log.info("ALARM_INGRESS traceId={} simulatedByUserId={} sourceSystem={} externalTicketId={} externalAlarmId={}",
                traceId, actor.userId(), sourceSystem, externalTicketId, externalAlarmId);

        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return alarmTxService.ingest(cmd);
            } catch (DataIntegrityViolationException ex) {
                if ((TicketCommandService.isConstraint(ex, "UK_WO_SOURCE")
                        || TicketCommandService.isConstraint(ex, "UK_ALARM_EXT"))
                        && attempt < 2) {
                    continue;
                }
                throw ex;
            }
        }
        throw new IllegalStateException("Unexpected alarm ingest retry exhaustion.");
    }

    private void tryAcquireRedisAdvisoryLock(String sourceSystem, String externalTicketId) {
        try {
            String keyJson = objectMapper.writeValueAsString(List.of(sourceSystem, externalTicketId));
            String lockKey = "wo:ingest:" + keyHasher.sha256Hex(keyJson);
            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(lockKey, UUID.randomUUID().toString(), Duration.ofSeconds(5));
            if (Boolean.FALSE.equals(acquired)) {
                Thread.sleep(50);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // Redis unavailable — fall back cleanly to Oracle locking
        }
    }
}
