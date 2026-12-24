package com.paul.work_order_backend.service.ticket;

import com.paul.work_order_backend.entity.AppUser;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.dto.ticket.WoDto;
import com.paul.work_order_backend.entity.WoEvent;
import com.paul.work_order_backend.entity.WoStatus;
import com.paul.work_order_backend.entity.WorkOrder;
import com.paul.work_order_backend.repository.WoEventRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class TicketMapper {

    private final AppUserRepository userRepository;
    private final WoEventRepository eventRepository;

    public TicketMapper(AppUserRepository userRepository, WoEventRepository eventRepository) {
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
    }

    public static String formatWoCode(long id) {
        return String.format("WO-%06d", id);
    }

    public static boolean canShowLastReworkReason(WoStatus status) {
        return status == WoStatus.WAITING_FT || status == WoStatus.IN_PROGRESS || status == WoStatus.PAUSED;
    }

    public WoDto toDto(WorkOrder wo) {
        String ftName = wo.getFtUserId() == null ? null
                : userRepository.findById(wo.getFtUserId()).map(AppUser::getFullName).orElse(null);
        String lastReworkReason = resolveLastReworkReason(wo);
        return toDto(wo, ftName, lastReworkReason);
    }

    public List<WoDto> toDtos(Collection<WorkOrder> orders) {
        if (orders.isEmpty()) {
            return List.of();
        }
        Set<Long> ftIds = new HashSet<>();
        List<Long> reworkCandidateIds = orders.stream()
                .filter(w -> canShowLastReworkReason(w.getStatus()) && w.getAssignmentNo() > 0)
                .map(WorkOrder::getId)
                .toList();
        for (WorkOrder w : orders) {
            if (w.getFtUserId() != null) {
                ftIds.add(w.getFtUserId());
            }
        }

        Map<Long, String> ftNames = new HashMap<>();
        if (!ftIds.isEmpty()) {
            for (AppUser u : userRepository.findByIdIn(ftIds)) {
                ftNames.put(u.getId(), u.getFullName());
            }
        }

        Map<String, String> reworkReasons = new HashMap<>();
        if (!reworkCandidateIds.isEmpty()) {
            for (WoEvent e : eventRepository.findReassignmentsByTicketIds(reworkCandidateIds)) {
                reworkReasons.put(e.getTicketId() + ":" + e.getAssignmentNo(), e.getReason());
            }
        }

        return orders.stream()
                .map(w -> {
                    String ftName = w.getFtUserId() != null ? ftNames.get(w.getFtUserId()) : null;
                    String reason = canShowLastReworkReason(w.getStatus())
                            ? reworkReasons.get(w.getId() + ":" + w.getAssignmentNo())
                            : null;
                    return toDto(w, ftName, reason);
                })
                .toList();
    }

    public String resolveLastReworkReason(WorkOrder wo) {
        if (!canShowLastReworkReason(wo.getStatus()) || wo.getAssignmentNo() <= 0) {
            return null;
        }
        return eventRepository.findReassignmentForTurn(wo.getId(), wo.getAssignmentNo())
                .map(WoEvent::getReason)
                .orElse(null);
    }

    public WoDto toDto(WorkOrder wo, String ftName, String lastReworkReason) {
        return new WoDto(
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
                wo.getClosedAt()
        );
    }
}
