package com.paul.work_order_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "wo_events")
@Getter
@Setter
@NoArgsConstructor
public class WoEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "seq_wo_events_gen")
    @SequenceGenerator(name = "seq_wo_events_gen", sequenceName = "seq_wo_events", allocationSize = 1)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "actor_id")
    private Long actorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_type", nullable = false, length = 12)
    private ActorType actorType;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 32)
    private WoAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 24)
    private WoStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 24)
    private WoStatus toStatus;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "assignment_no", nullable = false)
    private long assignmentNo;

    @Column(name = "ft_user_id")
    private Long ftUserId;

    @Column(name = "wo_version", nullable = false)
    private long woVersion;
}
