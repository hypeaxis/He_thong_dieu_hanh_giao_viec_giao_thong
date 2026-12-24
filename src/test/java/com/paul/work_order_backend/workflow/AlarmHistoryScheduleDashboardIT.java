package com.paul.work_order_backend.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.service.schedule.ScheduleScanner;
import com.paul.work_order_backend.entity.WorkSchedule;
import com.paul.work_order_backend.repository.WorkScheduleRepository;
import com.paul.work_order_backend.support.BaseIntegrationIT;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.JsonNode;

class AlarmHistoryScheduleDashboardIT extends BaseIntegrationIT {

    @Autowired
    private WorkScheduleRepository scheduleRepository;

    @Autowired
    private ScheduleScanner scheduleScanner;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private JsonNode login(String username, String password) throws Exception {
        String body = restClient.post().uri("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", username, "password", password))
                .retrieve().body(String.class);
        return objectMapper.readTree(body);
    }

    @Test
    void q15_q17_q18_alarmsIsolationPriorityUpgradeLeadingZeroAndTerminalReplay() throws Exception {
        String jwtCd = login("cd.demo", envOrFail("SEED_CD_PASSWORD")).path("accessToken").asString();
        String run = "ALM-" + UUID.randomUUID().toString().substring(0, 6);

        // Q15 & leading zero "00042"
        JsonNode w1 = objectMapper.readTree(restClient.post().uri("/alarms")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sourceSystem", "gnoc", "externalTicketId", "00042-" + run, "externalAlarmId", "A1",
                        "alarmCode", "POWER_FAIL", "targetObject", "BTS_HN_01", "severity", "MAJOR", "title", "T1"))
                .retrieve().body(String.class));
        assertThat(w1.path("sourceSystem").asString()).isEqualTo("GNOC");
        assertThat(w1.path("externalTicketId").asString()).isEqualTo("00042-" + run);
        assertThat(w1.path("priority").asString()).isEqualTo("P2");
        assertThat(w1.path("version").asLong()).isEqualTo(1L);

        JsonNode w2 = objectMapper.readTree(restClient.post().uri("/alarms")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sourceSystem", "GNOC", "externalTicketId", "00043-" + run, "externalAlarmId", "A1",
                        "alarmCode", "POWER_FAIL", "targetObject", "BTS_HN_01", "severity", "MAJOR", "title", "T2"))
                .retrieve().body(String.class));
        JsonNode w3 = objectMapper.readTree(restClient.post().uri("/alarms")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sourceSystem", "NOCPRO", "externalTicketId", "00042-" + run, "externalAlarmId", "A1",
                        "alarmCode", "POWER_FAIL", "targetObject", "BTS_HN_01", "severity", "MAJOR", "title", "T3"))
                .retrieve().body(String.class));
        assertThat(w1.path("ticketId").asLong()).isNotEqualTo(w2.path("ticketId").asLong());
        assertThat(w1.path("ticketId").asLong()).isNotEqualTo(w3.path("ticketId").asLong());

        // Q18: A2 CRITICAL -> P1 v2; duplicate A2 -> P1 v2; A3 WARNING -> P1 v3
        JsonNode u1 = objectMapper.readTree(restClient.post().uri("/alarms")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sourceSystem", "GNOC", "externalTicketId", "00042-" + run, "externalAlarmId", "A2",
                        "alarmCode", "BATT_CRIT", "targetObject", "BTS_HN_01", "severity", "CRITICAL", "title", "Changed"))
                .retrieve().body(String.class));
        assertThat(u1.path("priority").asString()).isEqualTo("P1");
        assertThat(u1.path("version").asLong()).isEqualTo(2L);
        assertThat(u1.path("title").asString()).isEqualTo("T1");

        JsonNode dup = objectMapper.readTree(restClient.post().uri("/alarms")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sourceSystem", "GNOC", "externalTicketId", "00042-" + run, "externalAlarmId", "A2",
                        "alarmCode", "BATT_CRIT", "targetObject", "BTS_HN_01", "severity", "WARNING", "title", "Dup"))
                .retrieve().body(String.class));
        assertThat(dup.path("version").asLong()).isEqualTo(2L);

        JsonNode u2 = objectMapper.readTree(restClient.post().uri("/alarms")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sourceSystem", "GNOC", "externalTicketId", "00042-" + run, "externalAlarmId", "A3",
                        "alarmCode", "WARN_1", "targetObject", "BTS_HN_01", "severity", "WARNING", "title", "Warn"))
                .retrieve().body(String.class));
        assertThat(u2.path("priority").asString()).isEqualTo("P1");
        assertThat(u2.path("version").asLong()).isEqualTo(3L);

        // Q17: CD rejects w1 -> replay with new alarm A4 returns 200 REJECTED_BY_CD v4 unchanged
        JsonNode rej = objectMapper.readTree(restClient.post().uri("/tickets/" + w1.path("ticketId").asLong() + "/reject")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("expectedVersion", 3, "reason", "Cảnh báo giả"))
                .retrieve().body(String.class));
        assertThat(rej.path("status").asString()).isEqualTo("REJECTED_BY_CD");
        assertThat(rej.path("version").asLong()).isEqualTo(4L);

        ResponseEntity<String> replayClosed = restClient.post().uri("/alarms")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("sourceSystem", "GNOC", "externalTicketId", "00042-" + run, "externalAlarmId", "A4",
                        "alarmCode", "NEW_AFTER_CLOSE", "targetObject", "BTS_HN_01", "severity", "CRITICAL", "title", "New"))
                .retrieve().toEntity(String.class);
        assertThat(replayClosed.getStatusCode().value()).isEqualTo(200);
        JsonNode rcJson = objectMapper.readTree(replayClosed.getBody());
        assertThat(rcJson.path("ticketId").asLong()).isEqualTo(w1.path("ticketId").asLong());
        assertThat(rcJson.path("status").asString()).isEqualTo("REJECTED_BY_CD");
        assertThat(rcJson.path("version").asLong()).isEqualTo(4L);
    }

    @Test
    void q21_q22_q23_q33_q34_schedulesScannerDashboardAndFtHistory() throws Exception {
        JsonNode admin = login("admin.demo", envOrFail("SEED_ADMIN_PASSWORD"));
        JsonNode cd = login("cd.demo", envOrFail("SEED_CD_PASSWORD"));
        JsonNode ftA = login("ft.a", envOrFail("SEED_FTA_PASSWORD"));
        String jwtAdmin = admin.path("accessToken").asString();
        String jwtCd = cd.path("accessToken").asString();
        String jwtA = ftA.path("accessToken").asString();
        long idA = ftA.path("user").path("id").asLong();
        String run = "SCH-" + UUID.randomUUID().toString().substring(0, 6);

        // Q21: Invalid cron -> 422 INVALID_CRON
        try {
            restClient.post().uri("/schedules")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("title", "Bad Cron", "priority", "P3", "ftUserId", idA,
                            "durationMinutes", 60, "cronExpr", "bad", "isActive", true))
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 422 INVALID_CRON");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(422);
            assertThat(objectMapper.readTree(ex.getResponseBodyAsString()).path("code").asString())
                    .isEqualTo("INVALID_CRON");
        }

        // L02 create active schedule -> v1
        JsonNode sch = objectMapper.readTree(restClient.post().uri("/schedules")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Lịch " + run, "priority", "P3", "ftUserId", idA,
                        "durationMinutes", 60, "cronExpr", "0 */5 * * * *", "isActive", true))
                .retrieve().body(String.class));
        long schId = sch.path("id").asLong();
        assertThat(sch.path("version").asLong()).isEqualTo(1L);
        assertThat(sch.path("nextRunAt").isNull()).isFalse();

        // L03 deactivate -> v2, nextRunAt null
        JsonNode schOff = objectMapper.readTree(restClient.patch().uri("/schedules/" + schId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("expectedVersion", 1, "isActive", false))
                .retrieve().body(String.class));
        assertThat(schOff.path("version").asLong()).isEqualTo(2L);
        assertThat(schOff.path("nextRunAt").isNull()).isTrue();

        // L04 run-now even when inactive -> 201 WAITING_FT v2, replay -> 200 same ticketId
        String runKey = UUID.randomUUID().toString();
        ResponseEntity<String> r1 = restClient.post().uri("/schedules/" + schId + "/run-now")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .header("Idempotency-Key", runKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{}").retrieve().toEntity(String.class);
        assertThat(r1.getStatusCode().value()).isEqualTo(201);
        JsonNode runWo = objectMapper.readTree(r1.getBody());
        assertThat(runWo.path("status").asString()).isEqualTo("WAITING_FT");
        assertThat(runWo.path("version").asLong()).isEqualTo(2L);
        assertThat(runWo.path("scheduledAt").isNull()).isTrue();

        ResponseEntity<String> r2 = restClient.post().uri("/schedules/" + schId + "/run-now")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .header("Idempotency-Key", runKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{}").retrieve().toEntity(String.class);
        assertThat(r2.getStatusCode().value()).isEqualTo(200);
        assertThat(objectMapper.readTree(r2.getBody()).path("ticketId").asLong())
                .isEqualTo(runWo.path("ticketId").asLong());

        // Q22: Simulate missed slot 16 minutes ago and run ScheduleScanner -> creates 1 WO for oldest slot & advances nextRunAt
        WorkSchedule entity = scheduleRepository.findById(schId).orElseThrow();
        entity.setActive(Boolean.TRUE);
        entity.setNextRunAt(OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(16));
        scheduleRepository.saveAndFlush(entity);

        int generated = scheduleScanner.scanOnce();
        assertThat(generated).isGreaterThanOrEqualTo(1);
        int secondPass = scheduleScanner.scanOnce();
        assertThat(secondPass).isZero();

        // Deactivate test schedule after test
        WorkSchedule updatedSch = scheduleRepository.findById(schId).orElseThrow();
        restClient.patch().uri("/schedules/" + schId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("expectedVersion", updatedSch.getVersion(), "isActive", false))
                .retrieve().body(String.class);

        // Q22: Schedule with inactive FT -> WAITING_CD v1, reason SCHEDULE_FT_INACTIVE
        String inactiveUser = "ft.off." + run.toLowerCase();
        JsonNode offFt = objectMapper.readTree(restClient.post().uri("/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", inactiveUser, "fullName", "FT Off", "role", "FT", "password", "FtOffPassword2026!"))
                .retrieve().body(String.class));
        long offFtId = offFt.path("id").asLong();
        JsonNode schInactiveFt = objectMapper.readTree(restClient.post().uri("/schedules")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("title", "Lịch FT Off " + run, "priority", "P3", "ftUserId", offFtId,
                        "durationMinutes", 30, "cronExpr", "0 */5 * * * *", "isActive", true))
                .retrieve().body(String.class));
        long schOffFtId = schInactiveFt.path("id").asLong();
        jdbcTemplate.update("UPDATE app_users SET is_active = 0 WHERE id = ?", offFtId);

        JsonNode fallbackWo = objectMapper.readTree(restClient.post().uri("/schedules/" + schOffFtId + "/run-now")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body("{}").retrieve().body(String.class));
        assertThat(fallbackWo.path("status").asString()).isEqualTo("WAITING_CD");
        assertThat(fallbackWo.path("version").asLong()).isEqualTo(1L);
        assertThat(fallbackWo.path("ftUserId").isNull()).isTrue();
        assertThat(fallbackWo.path("dueAt").isNull()).isFalse();

        // PATCH only deactivating schedule with inactive FT is allowed
        JsonNode turnedOff = objectMapper.readTree(restClient.patch().uri("/schedules/" + schOffFtId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("expectedVersion", 1, "isActive", false))
                .retrieve().body(String.class));
        assertThat(turnedOff.path("isActive").asBoolean()).isFalse();

        // Q33: A09 history query for FT A today (VN timezone), plus FT role 403 & invalid date 400 & from>to 422
        LocalDate todayVn = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        JsonNode hist = objectMapper.readTree(restClient.get()
                .uri("/users/" + idA + "/history?from=" + todayVn + "&to=" + todayVn + "&page=0&size=20")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .retrieve().body(String.class));
        assertThat(hist.path("total").asLong()).isGreaterThanOrEqualTo(1L);

        // Inactive FT can still be queried by ID in A09
        ResponseEntity<String> inactiveHist = restClient.get()
                .uri("/users/" + offFtId + "/history?from=" + todayVn + "&to=" + todayVn + "&page=0&size=20")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                .retrieve().toEntity(String.class);
        assertThat(inactiveHist.getStatusCode().value()).isEqualTo(200);

        // FT calling A09 -> 403
        try {
            restClient.get().uri("/users/" + idA + "/history?from=" + todayVn + "&to=" + todayVn)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 403 for FT on A09");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(403);
        }

        // from > to -> 422
        try {
            restClient.get().uri("/users/" + idA + "/history?from=" + todayVn.plusDays(1) + "&to=" + todayVn)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 422 for from > to");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(422);
        }

        // Q23 & Q34: D01 summary consistency with T02 total and overdue
        JsonNode summary = objectMapper.readTree(restClient.get().uri("/dashboard/summary")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .retrieve().body(String.class));
        JsonNode t02All = objectMapper.readTree(restClient.get().uri("/tickets?page=0&size=1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .retrieve().body(String.class));
        JsonNode t02Overdue = objectMapper.readTree(restClient.get().uri("/tickets?overdue=true&page=0&size=1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                .retrieve().body(String.class));

        long total = summary.path("total").asLong();
        assertThat(total).isEqualTo(t02All.path("total").asLong());
        assertThat(summary.path("overdue").asLong()).isEqualTo(t02Overdue.path("total").asLong());
        long statusSum = 0;
        for (var entry : summary.path("byStatus").properties()) {
            statusSum += entry.getValue().asLong();
        }
        assertThat(statusSum).isEqualTo(total);
        long expectedCdQueue = summary.path("byStatus").path("WAITING_CD").asLong()
                + summary.path("byStatus").path("PENDING_APPROVAL").asLong();
        assertThat(summary.path("cdQueue").asLong()).isEqualTo(expectedCdQueue);

        // FT calling D01 -> 403
        try {
            restClient.get().uri("/dashboard/summary")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 403 for FT on D01");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(403);
        }
    }
}
