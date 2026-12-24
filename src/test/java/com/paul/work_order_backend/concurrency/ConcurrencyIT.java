package com.paul.work_order_backend.concurrency;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.JsonNode;

class ConcurrencyIT extends BaseIntegrationIT {

    private static final int ROUNDS = 10;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private JsonNode login(String username, String password) throws Exception {
        String body = restClient.post().uri("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", username, "password", password))
                .retrieve().body(String.class);
        return objectMapper.readTree(body);
    }

    private record RaceResult(int status1, String body1, int status2, String body2) {
    }

    private RaceResult runConcurrentPair(Callable<ResponseEntity<String>> task1, Callable<ResponseEntity<String>> task2)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            Future<Object[]> f1 = pool.submit(() -> executeWithBarrier(ready, go, task1));
            Future<Object[]> f2 = pool.submit(() -> executeWithBarrier(ready, go, task2));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            Object[] r1 = f1.get(15, TimeUnit.SECONDS);
            Object[] r2 = f2.get(15, TimeUnit.SECONDS);
            return new RaceResult((int) r1[0], (String) r1[1], (int) r2[0], (String) r2[1]);
        } finally {
            pool.shutdownNow();
        }
    }

    private Object[] executeWithBarrier(
            CountDownLatch ready, CountDownLatch go, Callable<ResponseEntity<String>> task) throws Exception {
        ready.countDown();
        assertThat(go.await(5, TimeUnit.SECONDS)).isTrue();
        try {
            ResponseEntity<String> res = task.call();
            return new Object[]{res.getStatusCode().value(), res.getBody()};
        } catch (HttpClientErrorException ex) {
            return new Object[]{ex.getStatusCode().value(), ex.getResponseBodyAsString()};
        }
    }

    @Test
    void q07_q16_q20_q27_q28_tenRoundsEachWithIndependentConnections() throws Exception {
        JsonNode cd = login("cd.demo", envOrFail("SEED_CD_PASSWORD"));
        JsonNode ftA = login("ft.a", envOrFail("SEED_FTA_PASSWORD"));
        JsonNode ftB = login("ft.b", envOrFail("SEED_FTB_PASSWORD"));
        String jwtCd = cd.path("accessToken").asString();
        String jwtA = ftA.path("accessToken").asString();
        long idA = ftA.path("user").path("id").asLong();
        long idB = ftB.path("user").path("id").asLong();
        String dueAt = OffsetDateTime.now(ZoneOffset.UTC).plusHours(2).toString();
        String runPrefix = "CONC-" + UUID.randomUUID().toString().substring(0, 6);

        // === Q07: 10 rounds concurrent assign A vs B ===
        for (int i = 0; i < ROUNDS; i++) {
            JsonNode f1 = objectMapper.readTree(restClient.post().uri("/tickets")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("title", runPrefix + "-Q07-" + i, "priority", "P2", "dueAt", dueAt))
                    .retrieve().body(String.class));
            long ticketId = f1.path("ticketId").asLong();

            RaceResult r = runConcurrentPair(
                    () -> restClient.post().uri("/tickets/" + ticketId + "/assign")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("expectedVersion", 1, "ftUserId", idA))
                            .retrieve().toEntity(String.class),
                    () -> restClient.post().uri("/tickets/" + ticketId + "/assign")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("expectedVersion", 1, "ftUserId", idB))
                            .retrieve().toEntity(String.class)
            );
            assertThat(List.of(r.status1(), r.status2())).containsExactlyInAnyOrder(200, 409);
            Integer assignedEvents = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM wo_events WHERE ticket_id = ? AND action = 'ASSIGNED'",
                    Integer.class, ticketId);
            assertThat(assignedEvents).isEqualTo(1);
        }

        // === Q16: 10 rounds concurrent N01 same (sourceSystem, externalTicketId, externalAlarmId) ===
        for (int i = 0; i < ROUNDS; i++) {
            String extTicket = runPrefix + "-Q16-" + i;
            Map<String, Object> payload = Map.of(
                    "sourceSystem", "GNOC",
                    "externalTicketId", extTicket,
                    "externalAlarmId", "AL-1",
                    "alarmCode", "POWER_FAIL",
                    "targetObject", "BTS_HN_01",
                    "severity", "MAJOR",
                    "title", "Q16 " + i
            );
            RaceResult r = runConcurrentPair(
                    () -> restClient.post().uri("/alarms")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(payload).retrieve().toEntity(String.class),
                    () -> restClient.post().uri("/alarms")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(payload).retrieve().toEntity(String.class)
            );
            assertThat(List.of(r.status1(), r.status2())).containsExactlyInAnyOrder(201, 200);
            long tid1 = objectMapper.readTree(r.body1()).path("ticketId").asLong();
            long tid2 = objectMapper.readTree(r.body2()).path("ticketId").asLong();
            assertThat(tid1).isEqualTo(tid2);
            Integer alarmCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM alarms WHERE ticket_id = ?", Integer.class, tid1);
            assertThat(alarmCount).isEqualTo(1);
        }

        // === Q20: 10 rounds concurrent T11 ok vs not_ok ===
        for (int i = 0; i < ROUNDS; i++) {
            JsonNode created = objectMapper.readTree(restClient.post().uri("/tickets")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("title", runPrefix + "-Q20-" + i, "priority", "P2", "dueAt", dueAt, "ftUserId", idA))
                    .retrieve().body(String.class));
            long ticketId = created.path("ticketId").asLong();
            restClient.post().uri("/tickets/" + ticketId + "/accept")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 2)).retrieve().body(String.class);
            restClient.post().uri("/tickets/" + ticketId + "/complete")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 3, "description", "Xong", "imageKeys", List.of()))
                    .retrieve().body(String.class);

            RaceResult r = runConcurrentPair(
                    () -> restClient.post().uri("/tickets/" + ticketId + "/approve")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("expectedVersion", 4, "decision", "ok"))
                            .retrieve().toEntity(String.class),
                    () -> restClient.post().uri("/tickets/" + ticketId + "/approve")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("expectedVersion", 4, "decision", "not_ok", "reason", "Làm lại", "ftUserId", idB))
                            .retrieve().toEntity(String.class)
            );
            assertThat(List.of(r.status1(), r.status2())).containsExactlyInAnyOrder(200, 409);
            Integer decisionEvents = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM wo_events WHERE ticket_id = ? AND action IN ('APPROVED','REASSIGNED')",
                    Integer.class, ticketId);
            assertThat(decisionEvents).isEqualTo(1);
        }

        // === Q27: 10 rounds concurrent T01 with same Idempotency-Key & payload ===
        for (int i = 0; i < ROUNDS; i++) {
            String key = UUID.randomUUID().toString();
            Map<String, Object> body = Map.of("title", runPrefix + "-Q27-" + i, "priority", "P3", "dueAt", dueAt);
            RaceResult r = runConcurrentPair(
                    () -> restClient.post().uri("/tickets")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                            .header("Idempotency-Key", key)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(body).retrieve().toEntity(String.class),
                    () -> restClient.post().uri("/tickets")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                            .header("Idempotency-Key", key)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(body).retrieve().toEntity(String.class)
            );
            assertThat(List.of(r.status1(), r.status2())).containsExactlyInAnyOrder(201, 200);
            long tid1 = objectMapper.readTree(r.body1()).path("ticketId").asLong();
            long tid2 = objectMapper.readTree(r.body2()).path("ticketId").asLong();
            assertThat(tid1).isEqualTo(tid2);
        }

        // === Q28: 10 rounds concurrent T10 complete on same version ===
        for (int i = 0; i < ROUNDS; i++) {
            JsonNode created = objectMapper.readTree(restClient.post().uri("/tickets")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("title", runPrefix + "-Q28-" + i, "priority", "P2", "dueAt", dueAt, "ftUserId", idA))
                    .retrieve().body(String.class));
            long ticketId = created.path("ticketId").asLong();
            restClient.post().uri("/tickets/" + ticketId + "/accept")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 2)).retrieve().body(String.class);

            RaceResult r = runConcurrentPair(
                    () -> restClient.post().uri("/tickets/" + ticketId + "/complete")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("expectedVersion", 3, "description", "Nộp 1", "imageKeys", List.of()))
                            .retrieve().toEntity(String.class),
                    () -> restClient.post().uri("/tickets/" + ticketId + "/complete")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("expectedVersion", 3, "description", "Nộp 2", "imageKeys", List.of()))
                            .retrieve().toEntity(String.class)
            );
            assertThat(List.of(r.status1(), r.status2())).containsExactlyInAnyOrder(200, 409);
            Integer evCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM wo_evidences WHERE ticket_id = ?", Integer.class, ticketId);
            assertThat(evCount).isEqualTo(1);
        }
    }
}
