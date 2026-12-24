package com.paul.work_order_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "alarms")
@Getter
@Setter
@NoArgsConstructor
public class Alarm {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "seq_alarms_gen")
    @SequenceGenerator(name = "seq_alarms_gen", sequenceName = "seq_alarms", allocationSize = 1)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "source_system", nullable = false, length = 40)
    private String sourceSystem;

    @Column(name = "external_alarm_id", nullable = false, length = 128)
    private String externalAlarmId;

    @Column(name = "alarm_code", nullable = false, length = 80)
    private String alarmCode;

    @Column(name = "target_object", nullable = false, length = 160)
    private String targetObject;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 16)
    private AlarmSeverity severity;

    @Lob
    @Column(name = "raw_payload", nullable = false)
    private String rawPayload;

    @Enumerated(EnumType.STRING)
    @Column(name = "alarm_status", nullable = false, length = 10)
    private AlarmStatus alarmStatus = AlarmStatus.ACTIVE;

    @Column(name = "received_at", nullable = false)
    private OffsetDateTime receivedAt;

    @Column(name = "cleared_at")
    private OffsetDateTime clearedAt;
}
