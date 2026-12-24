package com.paul.work_order_backend.service.dashboard;

import com.paul.work_order_backend.dto.dashboard.SummaryDto;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SummaryQueryService {

    private final EntityManager entityManager;
    private final Clock clock;

    public SummaryQueryService(EntityManager entityManager, Clock clock) {
        this.entityManager = entityManager;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public SummaryDto getSummary() {
        OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
        Object[] row = (Object[]) entityManager.createQuery("""
                SELECT
                    COUNT(w),
                    COALESCE(SUM(CASE WHEN w.status = 'WAITING_CD' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.status = 'WAITING_FT' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.status = 'IN_PROGRESS' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.status = 'PAUSED' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.status = 'PENDING_APPROVAL' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.status = 'CLOSED' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.status = 'REJECTED_BY_CD' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.priority = 'P1' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.priority = 'P2' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.priority = 'P3' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.priority = 'P4' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.source = 'ALARM' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.source = 'MANUAL' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.source = 'SCHEDULED' THEN 1 ELSE 0 END), 0),
                    COALESCE(SUM(CASE WHEN w.dueAt IS NOT NULL AND w.dueAt < :now
                        AND w.status NOT IN ('CLOSED', 'REJECTED_BY_CD') THEN 1 ELSE 0 END), 0)
                FROM WorkOrder w
                """)
                .setParameter("now", now)
                .getSingleResult();

        long total = toLong(row[0]);
        long waitingCd = toLong(row[1]);
        long waitingFt = toLong(row[2]);
        long inProgress = toLong(row[3]);
        long paused = toLong(row[4]);
        long pendingApproval = toLong(row[5]);
        long closed = toLong(row[6]);
        long rejectedByCd = toLong(row[7]);

        Map<String, Long> byStatus = new LinkedHashMap<>();
        byStatus.put("WAITING_CD", waitingCd);
        byStatus.put("WAITING_FT", waitingFt);
        byStatus.put("IN_PROGRESS", inProgress);
        byStatus.put("PAUSED", paused);
        byStatus.put("PENDING_APPROVAL", pendingApproval);
        byStatus.put("CLOSED", closed);
        byStatus.put("REJECTED_BY_CD", rejectedByCd);

        Map<String, Long> byPriority = new LinkedHashMap<>();
        byPriority.put("P1", toLong(row[8]));
        byPriority.put("P2", toLong(row[9]));
        byPriority.put("P3", toLong(row[10]));
        byPriority.put("P4", toLong(row[11]));

        Map<String, Long> bySource = new LinkedHashMap<>();
        bySource.put("ALARM", toLong(row[12]));
        bySource.put("MANUAL", toLong(row[13]));
        bySource.put("SCHEDULED", toLong(row[14]));

        long overdue = toLong(row[15]);
        long cdQueue = waitingCd + pendingApproval;

        return new SummaryDto(total, byStatus, byPriority, bySource, overdue, cdQueue);
    }

    private long toLong(Object val) {
        return val == null ? 0L : ((Number) val).longValue();
    }
}
