package com.paul.work_order_backend.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.integration.push.PushType;
import com.paul.work_order_backend.service.ticket.TicketStateMachine;
import com.paul.work_order_backend.entity.ActorType;
import com.paul.work_order_backend.entity.Priority;
import com.paul.work_order_backend.entity.WoAction;
import com.paul.work_order_backend.entity.WoSource;
import com.paul.work_order_backend.entity.WoStatus;
import com.paul.work_order_backend.entity.WorkOrder;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;

class TicketStateMachineTest {

    private final TicketStateMachine sm = new TicketStateMachine();
    private final OffsetDateTime now = OffsetDateTime.of(2026, 12, 20, 2, 0, 0, 0, ZoneOffset.UTC);

    private WorkOrder newWo(WoStatus status, Long ftUserId, OffsetDateTime dueAt) {
        WorkOrder wo = new WorkOrder();
        wo.setId(101L);
        wo.setWoCode("WO-000101");
        wo.setSource(WoSource.ALARM);
        wo.setPriority(Priority.P2);
        wo.setTitle("Test WO");
        wo.setStatus(status);
        wo.setVersion(1L);
        wo.setAssignmentNo(ftUserId == null ? 0L : 1L);
        wo.setFtUserId(ftUserId);
        wo.setDueAt(dueAt);
        wo.setCreatedAt(now);
        return wo;
    }

    @Test
    void q31_fullHappyPath12EventsShouldFollowMatrixExactly() {
        WorkOrder wo = newWo(WoStatus.WAITING_CD, null, null);
        var s01 = sm.create(wo, ActorType.SOURCE, null, null, now);
        assertThat(s01.event().getAction()).isEqualTo(WoAction.CREATED);
        assertThat(wo.getVersion()).isEqualTo(1L);

        var s02a = sm.assign(wo, ActorType.CD, 20L, 31L, now.plusHours(2), now);
        assertThat(s02a.pushType()).isEqualTo(PushType.ASSIGNED);
        assertThat(wo.getAssignmentNo()).isEqualTo(1L);
        assertThat(wo.getVersion()).isEqualTo(2L);

        var s04 = sm.ftReject(wo, 31L, "Ngoài địa bàn", now);
        assertThat(wo.getStatus()).isEqualTo(WoStatus.WAITING_CD);
        assertThat(wo.getFtUserId()).isNull();
        assertThat(s04.event().getFtUserId()).isEqualTo(31L);
        assertThat(wo.getVersion()).isEqualTo(3L);

        var s02b = sm.assign(wo, ActorType.CD, 20L, 32L, null, now);
        assertThat(s02b.pushType()).isEqualTo(PushType.ASSIGNED);
        assertThat(wo.getAssignmentNo()).isEqualTo(2L);
        assertThat(wo.getVersion()).isEqualTo(4L);

        sm.accept(wo, 32L, now);
        assertThat(wo.getStatus()).isEqualTo(WoStatus.IN_PROGRESS);
        sm.pause(wo, 32L, "Chờ điện", now);
        assertThat(wo.getStatus()).isEqualTo(WoStatus.PAUSED);
        sm.resume(wo, 32L, now);
        assertThat(wo.getStatus()).isEqualTo(WoStatus.IN_PROGRESS);
        sm.complete(wo, 32L, now);
        assertThat(wo.getStatus()).isEqualTo(WoStatus.PENDING_APPROVAL);

        var s09 = sm.reassign(wo, 20L, 32L, "Chụp lại", now);
        assertThat(s09.pushType()).isEqualTo(PushType.REASSIGNED);
        assertThat(wo.getStatus()).isEqualTo(WoStatus.WAITING_FT);
        assertThat(wo.getAssignmentNo()).isEqualTo(3L);

        sm.accept(wo, 32L, now);
        sm.complete(wo, 32L, now);
        var s10 = sm.approve(wo, 20L, now);
        assertThat(s10.pushType()).isEqualTo(PushType.CLOSED);
        assertThat(wo.getStatus()).isEqualTo(WoStatus.CLOSED);
        assertThat(wo.getClosedAt()).isNotNull();
        assertThat(wo.getVersion()).isEqualTo(12L);
    }

    @Test
    void q31_outOfMatrixTransitionsMustBeRejectedWithCorrectErrorCode() {
        for (WoStatus status : EnumSet.allOf(WoStatus.class)) {
            if (status != WoStatus.WAITING_CD) {
                WorkOrder wo = newWo(status, 31L, now.plusHours(2));
                assertThatThrownBy(() -> sm.assign(wo, ActorType.CD, 20L, 32L, null, now))
                        .isInstanceOf(ApiException.class)
                        .extracting(e -> ((ApiException) e).getCode())
                        .isEqualTo(ErrorCode.INVALID_STATE);
                assertThatThrownBy(() -> sm.cdReject(wo, 20L, "Lý do", now))
                        .isInstanceOf(ApiException.class)
                        .extracting(e -> ((ApiException) e).getCode())
                        .isEqualTo(ErrorCode.INVALID_STATE);
            }
            if (status != WoStatus.WAITING_FT) {
                WorkOrder wo = newWo(status, 31L, now.plusHours(2));
                assertThatThrownBy(() -> sm.accept(wo, 31L, now))
                        .isInstanceOf(ApiException.class)
                        .extracting(e -> ((ApiException) e).getCode())
                        .isEqualTo(ErrorCode.INVALID_STATE);
                assertThatThrownBy(() -> sm.ftReject(wo, 31L, "Lý do", now))
                        .isInstanceOf(ApiException.class)
                        .extracting(e -> ((ApiException) e).getCode())
                        .isEqualTo(ErrorCode.INVALID_STATE);
            }
            if (status != WoStatus.IN_PROGRESS) {
                WorkOrder wo = newWo(status, 31L, now.plusHours(2));
                assertThatThrownBy(() -> sm.pause(wo, 31L, "Lý do", now))
                        .isInstanceOf(ApiException.class)
                        .extracting(e -> ((ApiException) e).getCode())
                        .isEqualTo(ErrorCode.INVALID_STATE);
                assertThatThrownBy(() -> sm.complete(wo, 31L, now))
                        .isInstanceOf(ApiException.class)
                        .extracting(e -> ((ApiException) e).getCode())
                        .isEqualTo(ErrorCode.INVALID_STATE);
            }
            if (status != WoStatus.PAUSED) {
                WorkOrder wo = newWo(status, 31L, now.plusHours(2));
                assertThatThrownBy(() -> sm.resume(wo, 31L, now))
                        .isInstanceOf(ApiException.class)
                        .extracting(e -> ((ApiException) e).getCode())
                        .isEqualTo(ErrorCode.INVALID_STATE);
            }
            if (status != WoStatus.PENDING_APPROVAL) {
                WorkOrder wo = newWo(status, 31L, now.plusHours(2));
                assertThatThrownBy(() -> sm.approve(wo, 20L, now))
                        .isInstanceOf(ApiException.class)
                        .extracting(e -> ((ApiException) e).getCode())
                        .isEqualTo(ErrorCode.INVALID_STATE);
                assertThatThrownBy(() -> sm.reassign(wo, 20L, 32L, "Lý do", now))
                        .isInstanceOf(ApiException.class)
                        .extracting(e -> ((ApiException) e).getCode())
                        .isEqualTo(ErrorCode.INVALID_STATE);
            }
        }

        // Wrong FT -> 404 NOT_FOUND
        WorkOrder ftOwned = newWo(WoStatus.WAITING_FT, 31L, now.plusHours(2));
        assertThatThrownBy(() -> sm.accept(ftOwned, 32L, now))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.NOT_FOUND);

        // Missing reason -> 422 VALIDATION_ERROR
        assertThatThrownBy(() -> sm.ftReject(ftOwned, 31L, "   ", now))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }
}
