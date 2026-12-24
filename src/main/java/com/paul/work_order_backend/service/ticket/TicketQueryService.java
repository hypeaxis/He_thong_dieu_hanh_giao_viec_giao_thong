package com.paul.work_order_backend.service.ticket;

import com.paul.work_order_backend.entity.Alarm;
import com.paul.work_order_backend.repository.AlarmRepository;
import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.service.evidence.EvidenceService;
import com.paul.work_order_backend.entity.AppUser;
import com.paul.work_order_backend.entity.UserRole;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.dto.ticket.WoDetailDto;
import com.paul.work_order_backend.dto.ticket.WoDto;
import com.paul.work_order_backend.entity.Priority;
import com.paul.work_order_backend.entity.WoEvent;
import com.paul.work_order_backend.entity.WoSource;
import com.paul.work_order_backend.entity.WoStatus;
import com.paul.work_order_backend.entity.WorkOrder;
import com.paul.work_order_backend.repository.WoEventRepository;
import com.paul.work_order_backend.repository.WorkOrderRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketQueryService {

    private final EntityManager entityManager;
    private final WorkOrderRepository workOrderRepository;
    private final AlarmRepository alarmRepository;
    private final WoEventRepository eventRepository;
    private final AppUserRepository userRepository;
    private final EvidenceService evidenceService;
    private final TicketMapper ticketMapper;
    private final Clock clock;

    public TicketQueryService(
            EntityManager entityManager,
            WorkOrderRepository workOrderRepository,
            AlarmRepository alarmRepository,
            WoEventRepository eventRepository,
            AppUserRepository userRepository,
            EvidenceService evidenceService,
            TicketMapper ticketMapper,
            Clock clock
    ) {
        this.entityManager = entityManager;
        this.workOrderRepository = workOrderRepository;
        this.alarmRepository = alarmRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.evidenceService = evidenceService;
        this.ticketMapper = ticketMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageDto<WoDto> listTickets(
            ActorPrincipal actor,
            String statusParam,
            WoSource source,
            Priority priority,
            Long ftUserId,
            String woCode,
            Boolean overdue,
            String sortParam,
            int page,
            int size
    ) {
        RequestValidation.validatePageAndSize(page, size);

        List<WoStatus> statuses = parseStatuses(statusParam);
        String orderBy = resolveOrderBy(sortParam);

        // FT is always scoped to their own ftUserId; requesting another ftUserId returns empty page
        Long effectiveFtUserId = ftUserId;
        if (actor.role() == UserRole.FT) {
            if (ftUserId != null && !Objects.equals(ftUserId, actor.userId())) {
                return new PageDto<>(List.of(), page, size, 0L);
            }
            effectiveFtUserId = actor.userId();
        }

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        Map<String, Object> params = new HashMap<>();

        if (!statuses.isEmpty()) {
            where.append(" AND w.status IN :statuses ");
            params.put("statuses", statuses);
        }
        if (source != null) {
            where.append(" AND w.source = :source ");
            params.put("source", source);
        }
        if (priority != null) {
            where.append(" AND w.priority = :priority ");
            params.put("priority", priority);
        }
        if (effectiveFtUserId != null) {
            where.append(" AND w.ftUserId = :ftUserId ");
            params.put("ftUserId", effectiveFtUserId);
        }
        String codeFilter = RequestValidation.trimToNull(woCode);
        if (codeFilter != null) {
            where.append(" AND UPPER(w.woCode) LIKE :woCode ");
            params.put("woCode", "%" + codeFilter.toUpperCase(Locale.ROOT) + "%");
        }
        if (Boolean.TRUE.equals(overdue)) {
            OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
            where.append(" AND w.dueAt IS NOT NULL AND w.dueAt < :now AND w.status NOT IN :terminalStatuses ");
            params.put("now", now);
            params.put("terminalStatuses", List.of(WoStatus.CLOSED, WoStatus.REJECTED_BY_CD));
        }

        TypedQuery<Long> countQuery = entityManager.createQuery(
                "SELECT COUNT(w) FROM WorkOrder w" + where, Long.class);
        TypedQuery<WorkOrder> dataQuery = entityManager.createQuery(
                "SELECT w FROM WorkOrder w" + where + orderBy, WorkOrder.class);
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            countQuery.setParameter(entry.getKey(), entry.getValue());
            dataQuery.setParameter(entry.getKey(), entry.getValue());
        }

        long total = countQuery.getSingleResult();
        if (total == 0) {
            return new PageDto<>(List.of(), page, size, 0L);
        }

        dataQuery.setFirstResult((int) RequestValidation.pageRequest(page, size).getOffset());
        dataQuery.setMaxResults(size);
        List<WorkOrder> orders = dataQuery.getResultList();
        return new PageDto<>(ticketMapper.toDtos(orders), page, size, total);
    }

    @Transactional(readOnly = true)
    public WoDetailDto getTicket(Long ticketId, ActorPrincipal actor) {
        RequestValidation.validatePositiveId(ticketId);
        for (int attempt = 0; attempt < 2; attempt++) {
            WorkOrder wo = workOrderRepository.findById(ticketId)
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy WO."));
            if (actor.role() == UserRole.FT && !Objects.equals(wo.getFtUserId(), actor.userId())) {
                throw ApiException.notFound("Không tìm thấy WO.");
            }
            long versionStart = wo.getVersion();

            List<Alarm> alarms = alarmRepository.listByTicketOrderByReceivedAtAndId(ticketId);
            List<WoEvent> events = eventRepository.listByTicketOrderByWoVersion(ticketId);
            List<WoDetailDto.EvidenceDto> evidences = evidenceService.buildVisibleEvidences(ticketId, actor, events);

            // Re-read current version directly from DB to ensure consistent snapshot
            Optional<Long> versionEndOpt = workOrderRepository.findCurrentVersionById(ticketId);
            if (versionEndOpt.isEmpty() || versionEndOpt.get() != versionStart) {
                entityManager.clear();
                if (attempt == 1) {
                    WorkOrder latest = workOrderRepository.findById(ticketId)
                            .orElseThrow(() -> ApiException.notFound("Không tìm thấy WO."));
                    if (actor.role() == UserRole.FT && !Objects.equals(latest.getFtUserId(), actor.userId())) {
                        throw ApiException.notFound("Không tìm thấy WO.");
                    }
                    throw ApiException.versionConflict("WO đang được cập nhật đồng thời. Hãy tải lại.", latest.getVersion());
                }
                continue;
            }

            Set<Long> userIds = new HashSet<>();
            if (wo.getFtUserId() != null) {
                userIds.add(wo.getFtUserId());
            }
            for (WoEvent e : events) {
                if (e.getActorId() != null) {
                    userIds.add(e.getActorId());
                }
            }
            Map<Long, String> userNames = new HashMap<>();
            if (!userIds.isEmpty()) {
                for (AppUser u : userRepository.findByIdIn(userIds)) {
                    userNames.put(u.getId(), u.getFullName());
                }
            }

            String ftName = wo.getFtUserId() != null ? userNames.get(wo.getFtUserId()) : null;
            String lastReworkReason = null;
            if (TicketMapper.canShowLastReworkReason(wo.getStatus()) && wo.getAssignmentNo() > 0) {
                for (WoEvent e : events) {
                    if (e.getAction() == com.paul.work_order_backend.entity.WoAction.REASSIGNED
                            && e.getAssignmentNo() == wo.getAssignmentNo()) {
                        lastReworkReason = e.getReason();
                    }
                }
            }

            List<WoDetailDto.AlarmItemDto> alarmDtos = alarms.stream()
                    .map(a -> new WoDetailDto.AlarmItemDto(
                            a.getExternalAlarmId(),
                            a.getAlarmCode(),
                            a.getTargetObject(),
                            a.getSeverity(),
                            a.getReceivedAt()))
                    .toList();

            List<WoDetailDto.WoEventDto> eventDtos = events.stream()
                    .map(e -> new WoDetailDto.WoEventDto(
                            e.getId(),
                            e.getActorType(),
                            e.getActorId(),
                            e.getActorId() != null ? userNames.get(e.getActorId()) : null,
                            e.getFtUserId(),
                            e.getAction(),
                            e.getFromStatus(),
                            e.getToStatus(),
                            e.getAssignmentNo(),
                            e.getWoVersion(),
                            e.getReason(),
                            e.getCreatedAt()))
                    .toList();

            return new WoDetailDto(
                    wo.getId(),
                    wo.getWoCode(),
                    wo.getSource(),
                    wo.getSourceSystem(),
                    wo.getExternalTicketId(),
                    wo.getScheduleId(),
                    wo.getScheduledAt(),
                    wo.getTitle(),
                    wo.getDescription(),
                    wo.getTargetObject(),
                    wo.getPriority(),
                    wo.getStatus(),
                    wo.getCdUserId(),
                    wo.getFtUserId(),
                    ftName,
                    wo.getAssignmentNo(),
                    wo.getVersion(),
                    lastReworkReason,
                    wo.getDueAt(),
                    wo.getCreatedAt(),
                    wo.getClosedAt(),
                    alarmDtos,
                    evidences,
                    eventDtos
            );
        }
        throw ApiException.versionConflict("WO đang thay đổi. Hãy tải lại.", null);
    }

    private List<WoStatus> parseStatuses(String statusParam) {
        if (statusParam == null || statusParam.isBlank()) {
            return List.of();
        }
        List<WoStatus> result = new ArrayList<>();
        for (String part : statusParam.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                throw ApiException.badRequest("Tham số status không hợp lệ.");
            }
            try {
                result.add(WoStatus.valueOf(trimmed));
            } catch (IllegalArgumentException ex) {
                throw ApiException.badRequest("Trạng thái status không hợp lệ: " + trimmed);
            }
        }
        return result;
    }

    private String resolveOrderBy(String sortParam) {
        if (sortParam == null || sortParam.isBlank() || "priority,asc".equals(sortParam)) {
            return " ORDER BY CASE w.priority WHEN 'P1' THEN 1 WHEN 'P2' THEN 2 WHEN 'P3' THEN 3 ELSE 4 END ASC,"
                    + " CASE WHEN w.dueAt IS NULL THEN 1 ELSE 0 END ASC, w.dueAt ASC, w.id ASC";
        }
        if ("createdAt,desc".equals(sortParam)) {
            return " ORDER BY w.createdAt DESC, w.id DESC";
        }
        throw ApiException.badRequest("Tham số sort chỉ hỗ trợ priority,asc hoặc createdAt,desc.");
    }
}
