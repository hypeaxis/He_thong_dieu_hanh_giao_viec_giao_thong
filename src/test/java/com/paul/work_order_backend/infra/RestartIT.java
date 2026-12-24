package com.paul.work_order_backend.infra;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.config.DemoDataSeeder;
import com.paul.work_order_backend.support.AppInstance;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Q17, Q35 and the last branch of Q05: the application is stopped and started again on the same WO_IT. */
class RestartIT {

    private static final String ALARM = "{\"sourceSystem\":\"GNOC\",\"externalTicketId\":\"RST-%s\",\"externalAlarmId\":\"A1\","
            + "\"alarmCode\":\"POWER_FAIL\",\"targetObject\":\"BTS_HN_01\",\"severity\":\"MAJOR\",\"title\":\"Restart\"}";

    @Test
    void q35_q05_dataSurvivesTheRestartSeedIsNotRepeatedAndDeviceNumbersStillCount() throws Exception {
        String alarm;
        String history;
        String device;
        String token;
        long id;
        Actor ftA;
        Actor ftB;
        JsonNode detailBefore;
        JsonNode historyBefore;
        List<Long> countsBefore;
        byte[] jpeg = WoApi.image("jpg", 320, 240);

        try (AppInstance first = AppInstance.start(Map.of())) {
            WoApi api = first.api();
            ftA = api.newFt("a");
            ftB = api.newFt("b");
            device = api.device("x");
            token = "tok-" + device;
            api.register(ftA, device, token, 10).ok(200);
            api.register(ftB, device, token, 12).ok(200);
            alarm = ALARM.formatted(api.run);
            id = api.send("POST", "/alarms", api.cd(), alarm).ok(201).path("ticketId").asLong();
            api.command(api.cd(), id, "assign", 1, "\"ftUserId\":" + ftB.id() + ",\"dueAt\":\"" + WoApi.inHours(5) + "\"").ok(200);
            api.command(ftB, id, "accept", 2, "").ok(200);
            api.command(ftB, id, "complete", 3, "\"description\":\"Trước khi dừng\"," + WoApi.keys(api.upload(ftB, id, 3, jpeg))).ok(200);
            LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
            history = "/users/" + ftB.id() + "/history?from=" + today.minusDays(1) + "&to=" + today;
            detailBefore = withoutLinks(api.detail(api.cd(), id).ok(200));
            historyBefore = api.send("GET", history, api.cd(), null).ok(200);
            assertThat(historyBefore.path("total").asLong()).isEqualTo(1);
            countsBefore = counts(api);
            assertThat(countsBefore.subList(0, 2)).as("4 sample accounts, 1 sample schedule").containsExactly(4L, 1L);
        }

        try (AppInstance second = AppInstance.start(Map.of())) {
            WoApi api = second.api();
            assertThat(counts(api)).as("rows after the restart").isEqualTo(countsBefore);
            JsonNode detail = api.detail(api.cd(), id).ok(200);
            assertThat(api.get(detail.path("evidences").get(0).path("images").get(0).path("getUrl").asString()).body()).isEqualTo(jpeg);
            assertThat(withoutLinks(detail)).isEqualTo(detailBefore);
            assertThat(api.send("GET", history, api.cd(), null).ok(200)).isEqualTo(historyBefore);
            assertThat(api.send("POST", "/alarms", api.cd(), alarm).ok(200).path("ticketId").asLong()).isEqualTo(id);
            assertThat(api.count("SELECT COUNT(*) FROM alarms WHERE ticket_id = ?", id)).isEqualTo(1);

            // Sessions from before the restart go on, and so does the device number
            api.register(ftB, device, token, 12).fails(409, "STALE_DEVICE_REGISTRATION");
            String binding12 = binding(api, device);
            assertThat(api.register(ftA, device, token, 13).ok(200).path("bindingId").asString()).isNotEqualTo(binding12);
            assertThat(api.jdbc.queryForObject("SELECT user_id || '|' || registration_seq || '|' || is_active FROM user_devices"
                    + " WHERE device_id = ?", String.class, device)).isEqualTo(ftA.id() + "|13|1");
            api.jdbc.update("UPDATE user_devices SET is_active = 0, push_token = NULL WHERE device_id = ?", device);
            api.jdbc.update("UPDATE app_users SET is_active = 0 WHERE id IN (?, ?)", ftA.id(), ftB.id());
        }
    }

    /** Finished tickets stay finished: neither a known nor a new alarm changes them, also after a restart. */
    @Test
    void q17_alarmsForFinishedTicketsChangeNothingAfterTheRestart() throws Exception {
        String rejectedTicket;
        String closedTicket;
        long rejected;
        long closed;
        try (AppInstance first = AppInstance.start(Map.of())) {
            WoApi api = first.api();
            Actor ft = api.newFtWithDevice("a");
            rejectedTicket = "Q17-R-" + api.run;
            closedTicket = "Q17-C-" + api.run;
            rejected = api.alarm("GNOC", rejectedTicket, "A1", "MAJOR").ok(201).path("ticketId").asLong();
            api.command(api.cd(), rejected, "reject", 1, "\"reason\":\"Cảnh báo giả\"").ok(200);
            closed = api.alarm("GNOC", closedTicket, "A1", "MAJOR").ok(201).path("ticketId").asLong();
            api.command(api.cd(), closed, "assign", 1, "\"ftUserId\":" + ft.id() + ",\"dueAt\":\"" + WoApi.inHours(5) + "\"").ok(200);
            api.command(ft, closed, "accept", 2, "").ok(200);
            assertThat(api.command(ft, closed, "complete", 3, "\"description\":\"Xong\"").ok(200).path("status").asString())
                    .as("T10 never closes by itself").isEqualTo("PENDING_APPROVAL");
            api.command(api.cd(), closed, "approve", 4, "\"decision\":\"ok\"").ok(200);
        }
        // The device of ft stays active, so a push sent by mistake would be recorded
        try (AppInstance second = AppInstance.start(Map.of())) {
            WoApi api = second.api();
            Map<String, Long> tickets = Map.of(rejectedTicket, rejected, closedTicket, closed);
            for (var t : tickets.entrySet()) {
                long id = t.getValue();
                String before = api.state(id);
                assertThat(before).contains(t.getKey().equals(closedTicket) ? "5|CLOSED|" : "2|REJECTED_BY_CD|");
                for (String alarmId : List.of("A1", "A2")) {
                    JsonNode wo = api.alarm("GNOC", t.getKey(), alarmId, "CRITICAL").ok(200);
                    assertThat(wo.path("ticketId").asLong()).isEqualTo(id);
                    assertThat(wo.path("priority").asString()).isEqualTo("P2");
                    assertThat(api.state(id)).as(alarmId + " on " + before).isEqualTo(before);
                    assertThat(api.count("SELECT COUNT(*) FROM alarms WHERE ticket_id = ?", id)).isEqualTo(1);
                }
            }
            String run = closedTicket.substring(closedTicket.length() - 8);
            api.jdbc.update("UPDATE user_devices SET is_active = 0, push_token = NULL WHERE device_id LIKE ?", "%-" + run);
            api.jdbc.update("UPDATE app_users SET is_active = 0 WHERE username LIKE ?", "it.%." + run);
        }
    }

    private static List<Long> counts(WoApi api) {
        return List.of(
                api.count("SELECT COUNT(*) FROM app_users WHERE username IN ('admin.demo','cd.demo','ft.a','ft.b')"),
                api.count("SELECT COUNT(*) FROM schedules WHERE title = ?", DemoDataSeeder.SEED_SCHEDULE_TITLE),
                api.count("SELECT COUNT(*) FROM app_users"),
                api.count("SELECT COUNT(*) FROM schedules"),
                api.count("SELECT COUNT(*) FROM work_orders"),
                api.count("SELECT COUNT(*) FROM wo_events"),
                api.count("SELECT COUNT(*) FROM alarms"));
    }

    private static String binding(WoApi api, String deviceId) {
        return api.jdbc.queryForObject("SELECT binding_id FROM user_devices WHERE device_id = ?", String.class, deviceId);
    }

    /** Signed links differ on every read. */
    private static JsonNode withoutLinks(JsonNode detail) {
        JsonNode copy = detail.deepCopy();
        copy.path("evidences").forEach(e -> e.path("images").forEach(i -> ((ObjectNode) i).remove(List.of("getUrl", "expiresAt"))));
        return copy;
    }
}
