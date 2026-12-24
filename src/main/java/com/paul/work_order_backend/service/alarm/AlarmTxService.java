package com.paul.work_order_backend.service.alarm;

import com.paul.work_order_backend.entity.Alarm;
import com.paul.work_order_backend.entity.AlarmSeverity;
import com.paul.work_order_backend.entity.AlarmStatus;
import com.paul.work_order_backend.repository.AlarmRepository;
import com.paul.work_order_backend.dto.ticket.WoDto;
import com.paul.work_order_backend.service.ticket.TicketMapper;
import com.paul.work_order_backend.service.ticket.TicketStateMachine;
import com.paul.work_order_backend.entity.ActorType;
import com.paul.work_order_backend.entity.Priority;
import com.paul.work_order_backend.entity.WoSource;
import com.paul.work_order_backend.entity.WorkOrder;
import com.paul.work_order_backend.repository.WoEventRepository;
import com.paul.work_order_backend.repository.WorkOrderRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AlarmTxService {

    public record IngestResult(boolean created, WoDto wo) {
    }

    public record NormalizedAlarm(
            String sourceSystem,
            String externalTicketId,
            String externalAlarmId,
            String alarmCode,
            String targetObject,
            AlarmSeverity severity,
            String title,
            String rawPayloadJson
    ) {
    }

    private final WorkOrderRepository workOrderRepository;
    private final AlarmRepository alarmRepository;
    private final WoEventRepository eventRepository;
    private final TicketStateMachine stateMachine;
    private final TicketMapper ticketMapper;
    private final Clock clock;

    public AlarmTxService(
            WorkOrderRepository workOrderRepository,
            AlarmRepository alarmRepository,
            WoEventRepository eventRepository,
            TicketStateMachine stateMachine,
            TicketMapper ticketMapper,
            Clock clock
    ) {
        this.workOrderRepository = workOrderRepository;
        this.alarmRepository = alarmRepository;
        this.eventRepository = eventRepository;
        this.stateMachine = stateMachine;
        this.ticketMapper = ticketMapper;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public IngestResult ingest(NormalizedAlarm cmd) {
        OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);

        Optional<WorkOrder> existingOpt = workOrderRepository.lockBySourceKey(
                cmd.sourceSystem(), cmd.externalTicketId());

        if (existingOpt.isEmpty()) {
            long id = workOrderRepository.nextId();
            WorkOrder wo = new WorkOrder();
            wo.setId(id);
            wo.setWoCode(TicketMapper.formatWoCode(id));
            wo.setSource(WoSource.ALARM);
            wo.setSourceSystem(cmd.sourceSystem());
            wo.setExternalTicketId(cmd.externalTicketId());
            wo.setTitle(cmd.title());
            wo.setTargetObject(cmd.targetObject());
            wo.setPriority(cmd.severity().toPriority());
            wo.setDueAt(null);
            wo.setApprovalMode("CD");

            TicketStateMachine.TransitionOutcome s01 = stateMachine.create(
                    wo, ActorType.SOURCE, null, null, now);

            workOrderRepository.saveAndFlush(wo);
            eventRepository.saveAndFlush(s01.event());

            Alarm alarm = buildAlarm(wo.getId(), cmd, now);
            alarmRepository.saveAndFlush(alarm);

            return new IngestResult(true, ticketMapper.toDto(wo));
        }

        WorkOrder wo = existingOpt.get();
        if (wo.getStatus().isTerminal()) {
            return new IngestResult(false, ticketMapper.toDto(wo));
        }

        Optional<Alarm> existingAlarm = alarmRepository.findByTicketIdAndExternalAlarmId(
                wo.getId(), cmd.externalAlarmId());
        if (existingAlarm.isPresent()) {
            return new IngestResult(false, ticketMapper.toDto(wo));
        }

        Alarm newAlarm = buildAlarm(wo.getId(), cmd, now);
        alarmRepository.saveAndFlush(newAlarm);

        Priority incomingPriority = cmd.severity().toPriority();
        if (incomingPriority.isHigherThan(wo.getPriority())) {
            wo.setPriority(incomingPriority);
        }
        wo.setVersion(wo.getVersion() + 1);
        workOrderRepository.saveAndFlush(wo);

        return new IngestResult(false, ticketMapper.toDto(wo));
    }

    private Alarm buildAlarm(Long ticketId, NormalizedAlarm cmd, OffsetDateTime now) {
        Alarm alarm = new Alarm();
        alarm.setTicketId(ticketId);
        alarm.setSourceSystem(cmd.sourceSystem());
        alarm.setExternalAlarmId(cmd.externalAlarmId());
        alarm.setAlarmCode(cmd.alarmCode());
        alarm.setTargetObject(cmd.targetObject());
        alarm.setSeverity(cmd.severity());
        alarm.setRawPayload(cmd.rawPayloadJson());
        alarm.setAlarmStatus(AlarmStatus.ACTIVE);
        alarm.setReceivedAt(now);
        alarm.setClearedAt(null);
        return alarm;
    }
}
