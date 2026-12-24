package com.paul.work_order_backend.dto.ticket;

import com.paul.work_order_backend.entity.AlarmSeverity;
import com.paul.work_order_backend.entity.ActorType;
import com.paul.work_order_backend.entity.Priority;
import com.paul.work_order_backend.entity.WoAction;
import com.paul.work_order_backend.entity.WoSource;
import com.paul.work_order_backend.entity.WoStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.List;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
        "ticketId", "woCode", "source", "sourceSystem", "externalTicketId", "scheduleId", "scheduledAt",
        "title", "description", "targetObject", "priority", "status", "cdUserId", "ftUserId", "ftName",
        "assignmentNo", "version", "lastReworkReason", "dueAt", "createdAt", "closedAt", "alarms",
        "evidences", "events"})
public record WoDetailDto(
        Long ticketId,
        String woCode,
        WoSource source,
        @Schema(nullable = true)
        String sourceSystem,
        @Schema(nullable = true)
        String externalTicketId,
        @Schema(nullable = true)
        Long scheduleId,
        @Schema(nullable = true)
        OffsetDateTime scheduledAt,
        String title,
        @Schema(nullable = true)
        String description,
        @Schema(nullable = true)
        String targetObject,
        Priority priority,
        WoStatus status,
        @Schema(nullable = true)
        Long cdUserId,
        @Schema(nullable = true)
        Long ftUserId,
        @Schema(nullable = true)
        String ftName,
        @Schema(minimum = "0")
        long assignmentNo,
        @Schema(minimum = "1")
        long version,
        @Schema(nullable = true)
        String lastReworkReason,
        @Schema(nullable = true)
        OffsetDateTime dueAt,
        OffsetDateTime createdAt,
        @Schema(nullable = true)
        OffsetDateTime closedAt,
        List<AlarmItemDto> alarms,
        List<EvidenceDto> evidences,
        List<WoEventDto> events
) {
    @Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
            "externalAlarmId", "alarmCode", "targetObject", "severity", "receivedAt"})
    public record AlarmItemDto(
            String externalAlarmId,
            String alarmCode,
            String targetObject,
            AlarmSeverity severity,
            OffsetDateTime receivedAt
    ) {
    }

    @Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
            requiredProperties = {"objectKey", "getUrl", "expiresAt", "errorCode"})
    public record EvidenceImageDto(
            String objectKey,
            @Schema(nullable = true)
            String getUrl,
            @Schema(nullable = true)
            OffsetDateTime expiresAt,
            @Schema(nullable = true)
            String errorCode
    ) {
    }

    @Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
            "assignmentNo", "submittedBy", "description", "images", "submittedAt", "reworkReason",
            "reworkedAt"})
    public record EvidenceDto(
            @Schema(minimum = "1")
            long assignmentNo,
            Long submittedBy,
            @Schema(nullable = true)
            String description,
            List<EvidenceImageDto> images,
            OffsetDateTime submittedAt,
            @Schema(nullable = true)
            String reworkReason,
            @Schema(nullable = true)
            OffsetDateTime reworkedAt
    ) {
    }

    @Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {
            "id", "actorType", "actorId", "actorName", "ftUserId", "action", "fromStatus", "toStatus",
            "assignmentNo", "woVersion", "reason", "createdAt"})
    public record WoEventDto(
            Long id,
            ActorType actorType,
            @Schema(nullable = true)
            Long actorId,
            @Schema(nullable = true)
            String actorName,
            @Schema(nullable = true)
            Long ftUserId,
            WoAction action,
            @Schema(nullable = true)
            WoStatus fromStatus,
            WoStatus toStatus,
            @Schema(minimum = "0")
            long assignmentNo,
            @Schema(minimum = "1")
            long woVersion,
            @Schema(nullable = true)
            String reason,
            OffsetDateTime createdAt
    ) {
    }
}
