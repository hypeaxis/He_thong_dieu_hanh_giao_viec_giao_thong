package com.paul.work_order_backend.service.schedule;

import com.paul.work_order_backend.entity.WorkSchedule;
import com.paul.work_order_backend.repository.WorkScheduleRepository;
import com.paul.work_order_backend.service.ticket.TicketCommandService;
import com.paul.work_order_backend.entity.WorkOrder;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ScheduleTickService {

    private static final Logger log = LoggerFactory.getLogger(ScheduleTickService.class);

    private final WorkScheduleRepository scheduleRepository;
    private final TicketCommandService ticketCommandService;
    private final ScheduleCalculator calculator;
    private final EntityManager entityManager;
    private final TransactionTemplate requiresNewTx;
    private final Clock clock;

    public ScheduleTickService(
            WorkScheduleRepository scheduleRepository,
            TicketCommandService ticketCommandService,
            ScheduleCalculator calculator,
            EntityManager entityManager,
            PlatformTransactionManager txManager,
            Clock clock
    ) {
        this.scheduleRepository = scheduleRepository;
        this.ticketCommandService = ticketCommandService;
        this.calculator = calculator;
        this.entityManager = entityManager;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    public Optional<Long> tick(Long scheduleId) {
        AtomicReference<OffsetDateTime> attemptedSlot = new AtomicReference<>();
        try {
            return requiresNewTx.execute(status -> createForDueSlot(scheduleId, attemptedSlot));
        } catch (DataIntegrityViolationException ex) {
            if (attemptedSlot.get() == null || !TicketCommandService.isConstraint(ex, "UX_WO_DUE_SLOT")) {
                throw ex;
            }
        }
        // The failed transaction is over: its slot can only be skipped in a new one
        requiresNewTx.executeWithoutResult(status -> skipTakenSlot(scheduleId, attemptedSlot.get()));
        return Optional.empty();
    }

    private Optional<Long> createForDueSlot(Long scheduleId, AtomicReference<OffsetDateTime> attemptedSlot) {
        Optional<WorkSchedule> opt = scheduleRepository.lockById(scheduleId);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        WorkSchedule schedule = opt.get();
        OffsetDateTime now = nowUtc();
        if (!Boolean.TRUE.equals(schedule.getActive())
                || schedule.getNextRunAt() == null
                || schedule.getNextRunAt().isAfter(now)) {
            return Optional.empty();
        }

        OffsetDateTime dueSlotUtc = schedule.getNextRunAt().withOffsetSameInstant(ZoneOffset.UTC);
        attemptedSlot.set(dueSlotUtc);
        OffsetDateTime nextRunAfterNow = calculator.computeNextRunAfter(schedule.getCronExpr(), now);
        String traceId = "sch-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        WorkOrder created = ticketCommandService.createScheduledTicketInTx(
                schedule.getId(),
                dueSlotUtc,
                null,
                null,
                schedule.getTitle(),
                schedule.getPriority(),
                schedule.getFtUserId(),
                schedule.getDurationMinutes(),
                now,
                traceId
        );
        moveTo(schedule, nextRunAfterNow);

        log.info("SCHEDULE_TICK_CREATED traceId={} scheduleId={} ticketId={} scheduledAt={} nextRunAt={}",
                traceId, schedule.getId(), created.getId(), dueSlotUtc, nextRunAfterNow);
        return Optional.of(created.getId());
    }

    /** Moves the schedule on only while it still points at the slot and that slot really has its work order. */
    private void skipTakenSlot(Long scheduleId, OffsetDateTime slotUtc) {
        WorkSchedule schedule = scheduleRepository.lockById(scheduleId).orElse(null);
        if (schedule == null
                || !Boolean.TRUE.equals(schedule.getActive())
                || schedule.getNextRunAt() == null
                || !schedule.getNextRunAt().isEqual(slotUtc)) {
            return;
        }
        long existing = entityManager.createQuery(
                        "SELECT COUNT(w) FROM WorkOrder w WHERE w.scheduleId = :scheduleId AND w.scheduledAt = :slot", Long.class)
                .setParameter("scheduleId", scheduleId)
                .setParameter("slot", slotUtc)
                .getSingleResult();
        if (existing == 0) {
            log.error("SCHEDULE_SLOT_STUCK scheduleId={} scheduledAt={} reason=duplicate reported but no work order found",
                    scheduleId, slotUtc);
            return;
        }
        OffsetDateTime nextRunAfterNow = calculator.computeNextRunAfter(schedule.getCronExpr(), nowUtc());
        moveTo(schedule, nextRunAfterNow);
        log.warn("SCHEDULE_TICK_DUPLICATE_SLOT scheduleId={} scheduledAt={} nextRunAt={}", scheduleId, slotUtc, nextRunAfterNow);
    }

    private void moveTo(WorkSchedule schedule, OffsetDateTime nextRunAt) {
        schedule.setNextRunAt(nextRunAt);
        schedule.setVersion(schedule.getVersion() + 1);
        scheduleRepository.saveAndFlush(schedule);
    }

    private OffsetDateTime nowUtc() {
        return OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
    }
}
