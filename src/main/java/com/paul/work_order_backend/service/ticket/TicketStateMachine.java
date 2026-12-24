package com.paul.work_order_backend.service.ticket;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.integration.push.PushType;
import com.paul.work_order_backend.entity.ActorType;
import com.paul.work_order_backend.entity.WoAction;
import com.paul.work_order_backend.entity.WoEvent;
import com.paul.work_order_backend.entity.WoStatus;
import com.paul.work_order_backend.entity.WorkOrder;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class TicketStateMachine {

    public record TransitionOutcome(WoEvent event, PushType pushType, Long pushTargetFtId) {
    }

    public TransitionOutcome create(
            WorkOrder wo,
            ActorType actorType,
            Long actorId,
            String reason,
            OffsetDateTime now
    ) {
        if (actorType == ActorType.FT) {
            throw ApiException.forbidden("FT không được tạo Work Order.");
        }
        wo.setStatus(WoStatus.WAITING_CD);
        wo.setVersion(1L);
        wo.setAssignmentNo(0L);
        wo.setFtUserId(null);
        wo.setClosedAt(null);
        wo.setCreatedAt(now);
        if (actorType == ActorType.CD) {
            wo.setCdUserId(actorId);
        }

        WoEvent event = buildEvent(wo, actorType, actorId, WoAction.CREATED, null, WoStatus.WAITING_CD,
                null, reason, now);
        return new TransitionOutcome(event, null, null);
    }

    public TransitionOutcome assign(
            WorkOrder wo,
            ActorType actorType,
            Long actorId,
            Long targetFtId,
            OffsetDateTime newDueAt,
            OffsetDateTime now
    ) {
        if (actorType != ActorType.CD && actorType != ActorType.SYSTEM) {
            throw ApiException.forbidden("Chỉ CD hoặc SYSTEM được giao việc.");
        }
        requireAssignable(wo);
        if (targetFtId == null) {
            throw ApiException.validation("ftUserId", "Cần chọn FT đích.");
        }
        if (wo.getDueAt() == null) {
            if (newDueAt == null) {
                throw ApiException.validation("dueAt", "WO chưa có hạn, bắt buộc nhập dueAt.");
            }
            if (!newDueAt.isAfter(now)) {
                throw ApiException.validation("dueAt", "Hạn hoàn thành phải sau thời điểm hiện tại.");
            }
            wo.setDueAt(newDueAt);
        } else if (newDueAt != null) {
            throw ApiException.validation("dueAt", "WO đã có hạn, không được gửi lại dueAt.");
        }

        WoStatus from = wo.getStatus();
        wo.setStatus(WoStatus.WAITING_FT);
        wo.setVersion(wo.getVersion() + 1);
        wo.setAssignmentNo(wo.getAssignmentNo() + 1);
        wo.setFtUserId(targetFtId);
        wo.setCdUserId(actorType == ActorType.CD ? actorId : null);

        WoEvent event = buildEvent(wo, actorType, actorId, WoAction.ASSIGNED, from, WoStatus.WAITING_FT,
                targetFtId, null, now);
        return new TransitionOutcome(event, PushType.ASSIGNED, targetFtId);
    }

    public TransitionOutcome cdReject(WorkOrder wo, Long cdUserId, String rawReason, OffsetDateTime now) {
        if (wo.getStatus() != WoStatus.WAITING_CD) {
            throw ApiException.invalidState("CD chỉ có thể từ chối WO ở trạng thái WAITING_CD.");
        }
        String reason = requireReason(rawReason);
        WoStatus from = wo.getStatus();
        wo.setStatus(WoStatus.REJECTED_BY_CD);
        wo.setVersion(wo.getVersion() + 1);
        wo.setCdUserId(cdUserId);
        wo.setFtUserId(null);
        wo.setClosedAt(now);

        WoEvent event = buildEvent(wo, ActorType.CD, cdUserId, WoAction.CD_REJECTED, from, WoStatus.REJECTED_BY_CD,
                null, reason, now);
        return new TransitionOutcome(event, null, null);
    }

    public TransitionOutcome ftReject(WorkOrder wo, Long ftUserId, String rawReason, OffsetDateTime now) {
        requireAssignedFt(wo, ftUserId);
        if (wo.getStatus() != WoStatus.WAITING_FT) {
            throw ApiException.invalidState("FT chỉ có thể từ chối WO ở trạng thái WAITING_FT.");
        }
        String reason = requireReason(rawReason);
        WoStatus from = wo.getStatus();
        wo.setStatus(WoStatus.WAITING_CD);
        wo.setVersion(wo.getVersion() + 1);
        wo.setFtUserId(null);

        WoEvent event = buildEvent(wo, ActorType.FT, ftUserId, WoAction.FT_REJECTED, from, WoStatus.WAITING_CD,
                ftUserId, reason, now);
        return new TransitionOutcome(event, null, null);
    }

    public TransitionOutcome accept(WorkOrder wo, Long ftUserId, OffsetDateTime now) {
        requireAssignedFt(wo, ftUserId);
        if (wo.getStatus() != WoStatus.WAITING_FT) {
            throw ApiException.invalidState("Chỉ có thể nhận việc ở trạng thái WAITING_FT.");
        }
        WoStatus from = wo.getStatus();
        wo.setStatus(WoStatus.IN_PROGRESS);
        wo.setVersion(wo.getVersion() + 1);

        WoEvent event = buildEvent(wo, ActorType.FT, ftUserId, WoAction.ACCEPTED, from, WoStatus.IN_PROGRESS,
                ftUserId, null, now);
        return new TransitionOutcome(event, null, null);
    }

    public TransitionOutcome pause(WorkOrder wo, Long ftUserId, String rawReason, OffsetDateTime now) {
        requireAssignedFt(wo, ftUserId);
        if (wo.getStatus() != WoStatus.IN_PROGRESS) {
            throw ApiException.invalidState("Chỉ có thể tạm dừng WO ở trạng thái IN_PROGRESS.");
        }
        String reason = requireReason(rawReason);
        WoStatus from = wo.getStatus();
        wo.setStatus(WoStatus.PAUSED);
        wo.setVersion(wo.getVersion() + 1);

        WoEvent event = buildEvent(wo, ActorType.FT, ftUserId, WoAction.PAUSED, from, WoStatus.PAUSED,
                ftUserId, reason, now);
        return new TransitionOutcome(event, null, null);
    }

    public TransitionOutcome resume(WorkOrder wo, Long ftUserId, OffsetDateTime now) {
        requireAssignedFt(wo, ftUserId);
        if (wo.getStatus() != WoStatus.PAUSED) {
            throw ApiException.invalidState("Chỉ có thể tiếp tục WO ở trạng thái PAUSED.");
        }
        WoStatus from = wo.getStatus();
        wo.setStatus(WoStatus.IN_PROGRESS);
        wo.setVersion(wo.getVersion() + 1);

        WoEvent event = buildEvent(wo, ActorType.FT, ftUserId, WoAction.RESUMED, from, WoStatus.IN_PROGRESS,
                ftUserId, null, now);
        return new TransitionOutcome(event, null, null);
    }

    public TransitionOutcome complete(WorkOrder wo, Long ftUserId, OffsetDateTime now) {
        requireAssignedFt(wo, ftUserId);
        if (wo.getStatus() != WoStatus.IN_PROGRESS) {
            throw ApiException.invalidState("Chỉ có thể hoàn thành WO ở trạng thái IN_PROGRESS.");
        }
        WoStatus from = wo.getStatus();
        wo.setStatus(WoStatus.PENDING_APPROVAL);
        wo.setVersion(wo.getVersion() + 1);

        WoEvent event = buildEvent(wo, ActorType.FT, ftUserId, WoAction.COMPLETED, from, WoStatus.PENDING_APPROVAL,
                ftUserId, null, now);
        return new TransitionOutcome(event, null, null);
    }

    public TransitionOutcome reassign(
            WorkOrder wo,
            Long cdUserId,
            Long targetFtId,
            String rawReason,
            OffsetDateTime now
    ) {
        requirePendingApproval(wo);
        String reason = requireReason(rawReason);
        if (targetFtId == null) {
            throw ApiException.validation("ftUserId", "Cần chọn FT đích khi yêu cầu làm lại.");
        }
        WoStatus from = wo.getStatus();
        wo.setStatus(WoStatus.WAITING_FT);
        wo.setVersion(wo.getVersion() + 1);
        wo.setAssignmentNo(wo.getAssignmentNo() + 1);
        wo.setCdUserId(cdUserId);
        wo.setFtUserId(targetFtId);

        WoEvent event = buildEvent(wo, ActorType.CD, cdUserId, WoAction.REASSIGNED, from, WoStatus.WAITING_FT,
                targetFtId, reason, now);
        return new TransitionOutcome(event, PushType.REASSIGNED, targetFtId);
    }

    public TransitionOutcome approve(WorkOrder wo, Long cdUserId, OffsetDateTime now) {
        requirePendingApproval(wo);
        WoStatus from = wo.getStatus();
        wo.setStatus(WoStatus.CLOSED);
        wo.setVersion(wo.getVersion() + 1);
        wo.setCdUserId(cdUserId);
        wo.setClosedAt(now);

        WoEvent event = buildEvent(wo, ActorType.CD, cdUserId, WoAction.APPROVED, from, WoStatus.CLOSED,
                wo.getFtUserId(), null, now);
        return new TransitionOutcome(event, PushType.CLOSED, wo.getFtUserId());
    }

    /** Lets the caller report a wrong state before it looks up the target FT. */
    public void requireAssignable(WorkOrder wo) {
        if (wo.getStatus() != WoStatus.WAITING_CD) {
            throw ApiException.invalidState("Chỉ có thể giao WO đang ở trạng thái WAITING_CD.");
        }
    }

    /** Lets the caller report a wrong state before it checks the decision and the target FT. */
    public void requirePendingApproval(WorkOrder wo) {
        if (wo.getStatus() != WoStatus.PENDING_APPROVAL) {
            throw ApiException.invalidState("Chỉ có thể duyệt hoặc yêu cầu làm lại WO ở trạng thái PENDING_APPROVAL.");
        }
    }

    private void requireAssignedFt(WorkOrder wo, Long ftUserId) {
        if (!Objects.equals(wo.getFtUserId(), ftUserId)) {
            throw ApiException.notFound("Không tìm thấy WO.");
        }
    }

    private String requireReason(String rawReason) {
        String trimmed = RequestValidation.trimToNull(rawReason);
        if (trimmed == null || trimmed.length() > 500) {
            throw ApiException.validation("reason", "Cần nhập lý do từ 1 đến 500 ký tự.");
        }
        return trimmed;
    }

    private WoEvent buildEvent(
            WorkOrder wo,
            ActorType actorType,
            Long actorId,
            WoAction action,
            WoStatus fromStatus,
            WoStatus toStatus,
            Long ftUserId,
            String reason,
            OffsetDateTime now
    ) {
        WoEvent event = new WoEvent();
        event.setTicketId(wo.getId());
        event.setActorType(actorType);
        event.setActorId(actorType == ActorType.CD || actorType == ActorType.FT ? actorId : null);
        event.setAction(action);
        event.setFromStatus(fromStatus);
        event.setToStatus(toStatus);
        event.setReason(reason);
        event.setCreatedAt(now);
        event.setAssignmentNo(wo.getAssignmentNo());
        event.setFtUserId(ftUserId);
        event.setWoVersion(wo.getVersion());
        return event;
    }
}
