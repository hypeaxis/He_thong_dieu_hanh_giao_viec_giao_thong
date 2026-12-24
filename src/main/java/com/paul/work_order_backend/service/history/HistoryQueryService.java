package com.paul.work_order_backend.service.history;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.dto.history.HistoryAttemptDto;
import com.paul.work_order_backend.dto.history.HistoryRowDto;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.entity.WoAction;
import com.paul.work_order_backend.entity.WoEvent;
import com.paul.work_order_backend.entity.WorkOrder;
import com.paul.work_order_backend.repository.WoEventRepository;
import com.paul.work_order_backend.repository.WorkOrderRepository;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HistoryQueryService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final AppUserRepository userRepository;
    private final WorkOrderRepository workOrderRepository;
    private final WoEventRepository eventRepository;
    private final EntityManager entityManager;

    public HistoryQueryService(
            AppUserRepository userRepository,
            WorkOrderRepository workOrderRepository,
            WoEventRepository eventRepository,
            EntityManager entityManager
    ) {
        this.userRepository = userRepository;
        this.workOrderRepository = workOrderRepository;
        this.eventRepository = eventRepository;
        this.entityManager = entityManager;
    }

    /** SERIALIZABLE gives every query one Oracle snapshot; READ COMMITTED takes a new one per statement. */
    @Transactional(readOnly = true, isolation = Isolation.SERIALIZABLE)
    public PageDto<HistoryRowDto> getFtHistory(Long ftUserId, String fromStr, String toStr, int page, int size) {
        RequestValidation.validatePositiveId(ftUserId);
        RequestValidation.validatePageAndSize(page, size);

        LocalDate fromDate = parseStrictDate(fromStr, "from");
        LocalDate toDate = parseStrictDate(toStr, "to");
        if (fromDate.isAfter(toDate)) {
            throw ApiException.validation("from", "Ngày from không được sau ngày to.");
        }

        // Allow querying inactive FT as long as user exists with role FT
        if (userRepository.findFtIncludingInactive(ftUserId).isEmpty()) {
            throw ApiException.notFound("Không tìm thấy nhân viên FT.");
        }

        OffsetDateTime startUtc = fromDate.atStartOfDay(VN_ZONE).toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC);
        OffsetDateTime endUtc = toDate.plusDays(1).atStartOfDay(VN_ZONE).toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC);

        // Count distinct tickets assigned to ftUserId in [startUtc, endUtc)
        Long totalObj = entityManager.createQuery("""
                SELECT COUNT(DISTINCT e.ticketId)
                FROM WoEvent e
                WHERE e.ftUserId = :ftUserId
                  AND e.action IN ('ASSIGNED', 'REASSIGNED')
                  AND e.createdAt >= :startUtc
                  AND e.createdAt < :endUtc
                """, Long.class)
                .setParameter("ftUserId", ftUserId)
                .setParameter("startUtc", startUtc)
                .setParameter("endUtc", endUtc)
                .getSingleResult();
        long total = totalObj == null ? 0L : totalObj;
        if (total == 0) {
            return new PageDto<>(List.of(), page, size, 0L);
        }

        // Page ticketIds ordered by MAX(createdAt) DESC, ticketId DESC
        List<Long> pageTicketIds = entityManager.createQuery("""
                SELECT e.ticketId
                FROM WoEvent e
                WHERE e.ftUserId = :ftUserId
                  AND e.action IN ('ASSIGNED', 'REASSIGNED')
                  AND e.createdAt >= :startUtc
                  AND e.createdAt < :endUtc
                GROUP BY e.ticketId
                ORDER BY MAX(e.createdAt) DESC, e.ticketId DESC
                """, Long.class)
                .setParameter("ftUserId", ftUserId)
                .setParameter("startUtc", startUtc)
                .setParameter("endUtc", endUtc)
                .setFirstResult((int) RequestValidation.pageRequest(page, size).getOffset())
                .setMaxResults(size)
                .getResultList();

        if (pageTicketIds.isEmpty()) {
            return new PageDto<>(List.of(), page, size, total);
        }

        // Batch load WOs and all events for these tickets in the same read snapshot
        Map<Long, WorkOrder> woMap = new HashMap<>();
        for (WorkOrder wo : workOrderRepository.findAllById(pageTicketIds)) {
            woMap.put(wo.getId(), wo);
        }
        Map<Long, List<WoEvent>> eventsByTicket = new HashMap<>();
        for (WoEvent e : eventRepository.findByTicketIdInOrderByWoVersion(pageTicketIds)) {
            eventsByTicket.computeIfAbsent(e.getTicketId(), k -> new ArrayList<>()).add(e);
        }

        List<HistoryRowDto> rows = new ArrayList<>();
        for (Long ticketId : pageTicketIds) {
            WorkOrder wo = woMap.get(ticketId);
            if (wo == null) {
                continue;
            }
            List<WoEvent> ticketEvents = eventsByTicket.getOrDefault(ticketId, List.of());
            rows.add(buildHistoryRow(ftUserId, wo, ticketEvents, startUtc, endUtc));
        }

        return new PageDto<>(rows, page, size, total);
    }

    public static HistoryRowDto buildHistoryRow(
            Long ftUserId,
            WorkOrder wo,
            List<WoEvent> ticketEvents,
            OffsetDateTime startUtc,
            OffsetDateTime endUtc
    ) {
        // Identify turns assigned to ftUserId within [startUtc, endUtc)
        List<WoEvent> matchingAssignments = ticketEvents.stream()
                .filter(e -> (e.getAction() == WoAction.ASSIGNED || e.getAction() == WoAction.REASSIGNED))
                .filter(e -> Objects.equals(e.getFtUserId(), ftUserId))
                .filter(e -> !e.getCreatedAt().isBefore(startUtc) && e.getCreatedAt().isBefore(endUtc))
                .sorted(Comparator.comparingLong(WoEvent::getAssignmentNo))
                .toList();

        Map<Long, WoEvent> reassignedByNewTurn = new HashMap<>();
        for (WoEvent e : ticketEvents) {
            if (e.getAction() == WoAction.REASSIGNED) {
                reassignedByNewTurn.put(e.getAssignmentNo(), e);
            }
        }

        List<HistoryAttemptDto> attempts = new ArrayList<>();
        OffsetDateTime firstAssignedAt = null;
        OffsetDateTime firstAcceptedAt = null;
        OffsetDateTime lastCompletedAt = null;
        long totalProcSeconds = 0L;
        boolean hasAnyCompletedTurn = false;
        long reworkCount = 0L;
        String latestRejectionReason = null;

        for (WoEvent assignEvt : matchingAssignments) {
            long turn = assignEvt.getAssignmentNo();
            OffsetDateTime assignedAt = assignEvt.getCreatedAt();
            if (firstAssignedAt == null) {
                firstAssignedAt = assignedAt;
            }

            OffsetDateTime acceptedAt = null;
            OffsetDateTime completedAt = null;
            OffsetDateTime rejectedAt = null;
            String rejectionReason = null;

            for (WoEvent e : ticketEvents) {
                if (e.getAssignmentNo() != turn) {
                    continue;
                }
                if (e.getAction() == WoAction.ACCEPTED && acceptedAt == null) {
                    acceptedAt = e.getCreatedAt();
                } else if (e.getAction() == WoAction.COMPLETED) {
                    completedAt = e.getCreatedAt();
                } else if (e.getAction() == WoAction.FT_REJECTED) {
                    rejectedAt = e.getCreatedAt();
                    rejectionReason = e.getReason();
                }
            }

            Long procSec = null;
            if (acceptedAt != null && completedAt != null) {
                procSec = Math.max(0L, Duration.between(acceptedAt, completedAt).getSeconds());
                totalProcSeconds += procSec;
                hasAnyCompletedTurn = true;
            }
            if (acceptedAt != null && firstAcceptedAt == null) {
                firstAcceptedAt = acceptedAt;
            }
            if (completedAt != null) {
                lastCompletedAt = completedAt;
            }
            if (rejectionReason != null) {
                latestRejectionReason = rejectionReason;
            }

            // Rework belongs to the FT who completed turn n if REASSIGNED opened turn n+1
            OffsetDateTime reworkedAt = null;
            String reworkReason = null;
            if (completedAt != null) {
                WoEvent reworkEvt = reassignedByNewTurn.get(turn + 1);
                if (reworkEvt != null) {
                    reworkedAt = reworkEvt.getCreatedAt();
                    reworkReason = reworkEvt.getReason();
                    reworkCount++;
                }
            }

            attempts.add(new HistoryAttemptDto(
                    turn,
                    assignedAt,
                    acceptedAt,
                    completedAt,
                    procSec,
                    rejectedAt,
                    rejectionReason,
                    reworkedAt,
                    reworkReason
            ));
        }

        return new HistoryRowDto(
                ftUserId,
                wo.getId(),
                wo.getWoCode(),
                wo.getTitle(),
                wo.getStatus(),
                firstAssignedAt,
                firstAcceptedAt,
                lastCompletedAt,
                wo.getClosedAt(),
                hasAnyCompletedTurn ? totalProcSeconds : null,
                reworkCount,
                latestRejectionReason,
                attempts
        );
    }

    private LocalDate parseStrictDate(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.badRequest("Thiếu tham số ngày bắt buộc: " + field);
        }
        try {
            // LocalDate also reads signed years and years of more than four digits; those are longer than this
            if (raw.length() == "YYYY-MM-DD".length()) {
                return LocalDate.parse(raw);
            }
        } catch (DateTimeParseException ignored) {
            // Refused below
        }
        throw ApiException.badRequest("Tham số ngày " + field + " phải đúng định dạng YYYY-MM-DD.");
    }
}
