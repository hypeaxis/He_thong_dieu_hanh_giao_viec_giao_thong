package com.paul.work_order_backend.service.schedule;

import com.paul.work_order_backend.config.AppProperties;
import com.paul.work_order_backend.repository.WorkScheduleRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ScheduleScanner {

    private static final Logger log = LoggerFactory.getLogger(ScheduleScanner.class);
    private static final int BATCH_SIZE = 50;

    private final WorkScheduleRepository scheduleRepository;
    private final ScheduleTickService tickService;
    private final AppProperties properties;
    private final Clock clock;

    public ScheduleScanner(
            WorkScheduleRepository scheduleRepository,
            ScheduleTickService tickService,
            AppProperties properties,
            Clock clock
    ) {
        this.scheduleRepository = scheduleRepository;
        this.tickService = tickService;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.schedule.scan-delay-ms:10000}")
    public void scheduledScan() {
        if (!properties.getSchedule().isEnabled()) {
            return;
        }
        scanOnce();
    }

    public int scanOnce() {
        OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
        List<Long> dueIds = scheduleRepository.findDueIds(now, PageRequest.of(0, BATCH_SIZE));
        int createdCount = 0;
        for (Long id : dueIds) {
            try {
                if (tickService.tick(id).isPresent()) {
                    createdCount++;
                }
            } catch (Exception ex) {
                log.error("SCHEDULE_SCAN_ITEM_FAILED scheduleId={} error={}", id, ex.getClass().getSimpleName(), ex);
            }
        }
        return createdCount;
    }
}
