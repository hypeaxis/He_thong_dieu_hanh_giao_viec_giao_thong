package com.paul.work_order_backend.entity;

import com.paul.work_order_backend.common.BooleanToIntConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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
@Table(name = "schedules")
@Getter
@Setter
@NoArgsConstructor
public class WorkSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "seq_schedules_gen")
    @SequenceGenerator(name = "seq_schedules_gen", sequenceName = "seq_schedules", allocationSize = 1)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "cron_expr", nullable = false, length = 120)
    private String cronExpr;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 2)
    private Priority priority;

    @Convert(converter = BooleanToIntConverter.class)
    @Column(name = "is_active", nullable = false)
    private Boolean active = Boolean.FALSE;

    @Column(name = "next_run_at")
    private OffsetDateTime nextRunAt;

    @Column(name = "version", nullable = false)
    private long version = 1L;

    @Column(name = "ft_user_id", nullable = false)
    private Long ftUserId;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;
}
