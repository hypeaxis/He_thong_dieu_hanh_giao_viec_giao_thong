package com.paul.work_order_backend.history;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.dto.history.HistoryRowDto;
import com.paul.work_order_backend.service.history.HistoryQueryService;
import com.paul.work_order_backend.entity.ActorType;
import com.paul.work_order_backend.entity.WoAction;
import com.paul.work_order_backend.entity.WoEvent;
import com.paul.work_order_backend.entity.WoStatus;
import com.paul.work_order_backend.entity.WorkOrder;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class HistoryDurationTest {

    private static WoEvent evt(
            long version, long turn, WoAction action, Long ftId, String reason, OffsetDateTime at) {
        WoEvent e = new WoEvent();
        e.setTicketId(205L);
        e.setWoVersion(version);
        e.setAssignmentNo(turn);
        e.setAction(action);
        e.setActorType(ActorType.FT);
        e.setFtUserId(ftId);
        e.setReason(reason);
        e.setCreatedAt(at);
        return e;
    }

    @Test
    void q33_shouldCompute1020SecondsForTwoTurnsAndAttributeReworkToSubmitter() {
        WorkOrder wo = new WorkOrder();
        wo.setId(205L);
        wo.setWoCode("WO-000205");
        wo.setTitle("Kiểm tra nguồn");
        wo.setStatus(WoStatus.CLOSED);
        wo.setClosedAt(OffsetDateTime.of(2026, 12, 17, 2, 35, 0, 0, ZoneOffset.UTC));

        OffsetDateTime start = OffsetDateTime.of(2026, 12, 16, 17, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime end = OffsetDateTime.of(2026, 12, 17, 17, 0, 0, 0, ZoneOffset.UTC);

        // Turn 1: A rejects; Turn 2: B accepts 02:00, completes 02:10 (600s), CD reassigns to B 02:20;
        // Turn 3: B accepts 02:25, completes 02:32 (420s), CD approves 02:35
        List<WoEvent> events = List.of(
                evt(2, 1, WoAction.ASSIGNED, 31L, null, OffsetDateTime.of(2026, 12, 17, 1, 50, 0, 0, ZoneOffset.UTC)),
                evt(3, 1, WoAction.FT_REJECTED, 31L, "Ngoài địa bàn", OffsetDateTime.of(2026, 12, 17, 1, 55, 0, 0, ZoneOffset.UTC)),
                evt(4, 2, WoAction.ASSIGNED, 32L, null, OffsetDateTime.of(2026, 12, 17, 1, 58, 0, 0, ZoneOffset.UTC)),
                evt(5, 2, WoAction.ACCEPTED, 32L, null, OffsetDateTime.of(2026, 12, 17, 2, 0, 0, 0, ZoneOffset.UTC)),
                evt(6, 2, WoAction.COMPLETED, 32L, null, OffsetDateTime.of(2026, 12, 17, 2, 10, 0, 0, ZoneOffset.UTC)),
                evt(7, 3, WoAction.REASSIGNED, 32L, "Cần ảnh mới", OffsetDateTime.of(2026, 12, 17, 2, 20, 0, 0, ZoneOffset.UTC)),
                evt(8, 3, WoAction.ACCEPTED, 32L, null, OffsetDateTime.of(2026, 12, 17, 2, 25, 0, 0, ZoneOffset.UTC)),
                evt(9, 3, WoAction.COMPLETED, 32L, null, OffsetDateTime.of(2026, 12, 17, 2, 32, 0, 0, ZoneOffset.UTC))
        );

        HistoryRowDto rowA = HistoryQueryService.buildHistoryRow(31L, wo, events, start, end);
        assertThat(rowA.processingSeconds()).isNull();
        assertThat(rowA.rejectionReason()).isEqualTo("Ngoài địa bàn");
        assertThat(rowA.reworkCount()).isZero();

        HistoryRowDto rowB = HistoryQueryService.buildHistoryRow(32L, wo, events, start, end);
        assertThat(rowB.processingSeconds()).isEqualTo(1020L);
        assertThat(rowB.reworkCount()).isEqualTo(1L);
        assertThat(rowB.attempts()).hasSize(2);
        assertThat(rowB.attempts().get(0).reworkReason()).isEqualTo("Cần ảnh mới");
        assertThat(rowB.attempts().get(1).reworkReason()).isNull();

        // When turn 3 is reassigned to FT C (33L), B still gets reworkCount=1 and 600s, C gets reworkCount=0 and 420s
        List<WoEvent> reassignedToC = List.of(
                evt(4, 2, WoAction.ASSIGNED, 32L, null, OffsetDateTime.of(2026, 12, 17, 1, 58, 0, 0, ZoneOffset.UTC)),
                evt(5, 2, WoAction.ACCEPTED, 32L, null, OffsetDateTime.of(2026, 12, 17, 2, 0, 0, 0, ZoneOffset.UTC)),
                evt(6, 2, WoAction.COMPLETED, 32L, null, OffsetDateTime.of(2026, 12, 17, 2, 10, 0, 0, ZoneOffset.UTC)),
                evt(7, 3, WoAction.REASSIGNED, 33L, "Cần ảnh mới", OffsetDateTime.of(2026, 12, 17, 2, 20, 0, 0, ZoneOffset.UTC)),
                evt(8, 3, WoAction.ACCEPTED, 33L, null, OffsetDateTime.of(2026, 12, 17, 2, 25, 0, 0, ZoneOffset.UTC)),
                evt(9, 3, WoAction.COMPLETED, 33L, null, OffsetDateTime.of(2026, 12, 17, 2, 32, 0, 0, ZoneOffset.UTC))
        );
        HistoryRowDto bOnly = HistoryQueryService.buildHistoryRow(32L, wo, reassignedToC, start, end);
        HistoryRowDto cOnly = HistoryQueryService.buildHistoryRow(33L, wo, reassignedToC, start, end);
        assertThat(bOnly.processingSeconds()).isEqualTo(600L);
        assertThat(bOnly.reworkCount()).isEqualTo(1L);
        assertThat(cOnly.processingSeconds()).isEqualTo(420L);
        assertThat(cOnly.reworkCount()).isZero();
    }
}
