package com.paul.work_order_backend.service.schedule;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.config.AppProperties;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

@Component
public class ScheduleCalculator {

    private final ZoneId zoneId;

    public ScheduleCalculator(AppProperties properties) {
        this.zoneId = ZoneId.of(properties.getSchedule().getZone());
    }

    public OffsetDateTime computeNextRunAfter(String rawCron, OffsetDateTime referenceUtc) {
        if (rawCron == null || rawCron.isBlank() || rawCron.trim().length() > 120) {
            throw ApiException.validation(ErrorCode.INVALID_CRON, "cronExpr", "Biểu thức cron không hợp lệ.");
        }
        CronExpression expr;
        try {
            expr = CronExpression.parse(rawCron.trim());
        } catch (IllegalArgumentException ex) {
            throw ApiException.validation(ErrorCode.INVALID_CRON, "cronExpr",
                    "Biểu thức cron phải đúng định dạng Spring 6 trường.");
        }
        ZonedDateTime refLocal = referenceUtc.atZoneSameInstant(zoneId);
        ZonedDateTime nextLocal = expr.next(refLocal);
        if (nextLocal == null) {
            throw ApiException.validation(ErrorCode.INVALID_CRON, "cronExpr",
                    "Biểu thức cron không xác định được lần chạy tiếp theo.");
        }
        return nextLocal.toOffsetDateTime().withOffsetSameInstant(ZoneOffset.UTC);
    }
}
