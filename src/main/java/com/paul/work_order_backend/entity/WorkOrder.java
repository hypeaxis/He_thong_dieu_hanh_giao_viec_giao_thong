package com.paul.work_order_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "work_orders")
@Getter
@Setter
@NoArgsConstructor
public class WorkOrder {

    @Id
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "wo_code", nullable = false, length = 32, unique = true)
    private String woCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12)
    private WoSource source;

    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "assignment_no", nullable = false)
    private long assignmentNo;

    @Column(name = "source_system", length = 40)
    private String sourceSystem;

    @Column(name = "external_ticket_id", length = 128)
    private String externalTicketId;

    @Column(name = "upstream_status", length = 10)
    private String upstreamStatus;

    @Column(name = "schedule_id")
    private Long scheduleId;

    @Column(name = "scheduled_at")
    private OffsetDateTime scheduledAt;

    @Column(name = "creation_key", length = 100, unique = true)
    private String creationKey;

    @Column(name = "creation_hash", length = 64)
    private String creationHash;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Lob
    @Column(name = "description")
    private String description;

    @Column(name = "target_object", length = 160)
    private String targetObject;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 2)
    private Priority priority;

    @Column(name = "cd_user_id")
    private Long cdUserId;

    @Column(name = "ft_user_id")
    private Long ftUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 24)
    private WoStatus status;

    @Column(name = "approval_mode", nullable = false, length = 8)
    private String approvalMode = "CD";

    @Column(name = "due_at")
    private OffsetDateTime dueAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "closed_at")
    private OffsetDateTime closedAt;

    @Column(name = "approver_type", length = 10)
    private String approverType;

    @Column(name = "ai_confidence", precision = 5, scale = 4)
    private BigDecimal aiConfidence;

    @Lob
    @Column(name = "ai_note")
    private String aiNote;
}
