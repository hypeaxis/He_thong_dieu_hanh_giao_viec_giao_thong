package com.paul.work_order_backend.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.config.AppProperties;
import com.paul.work_order_backend.service.schedule.ScheduleCalculator;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class ScheduleCalculatorTest {

    @Test
    void shouldComputeNextRunInVietnamTimezoneAndRejectInvalidCron() {
        AppProperties props = new AppProperties();
        props.getSchedule().setZone("Asia/Ho_Chi_Minh");
        ScheduleCalculator calc = new ScheduleCalculator(props);

        // 01:16Z -> next 5-minute slot is 01:20Z
        OffsetDateTime ref = OffsetDateTime.of(2026, 12, 17, 1, 16, 0, 0, ZoneOffset.UTC);
        OffsetDateTime next = calc.computeNextRunAfter("0 */5 * * * *", ref);
        assertThat(next).isEqualTo(OffsetDateTime.of(2026, 12, 17, 1, 20, 0, 0, ZoneOffset.UTC));

        // 08:30 VN = 01:30 UTC
        OffsetDateTime nextDaily = calc.computeNextRunAfter("0 30 8 * * *", ref);
        assertThat(nextDaily).isEqualTo(OffsetDateTime.of(2026, 12, 17, 1, 30, 0, 0, ZoneOffset.UTC));

        assertThatThrownBy(() -> calc.computeNextRunAfter("not a cron", ref))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getCode())
                .isEqualTo(ErrorCode.INVALID_CRON);
    }
}
