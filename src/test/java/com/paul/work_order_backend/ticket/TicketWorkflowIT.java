package com.paul.work_order_backend.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Reply;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import tools.jackson.databind.JsonNode;

/** Work order life cycle of docs/wo-be/12-TEST-PLAN.md: the branches of Q06, Q07, Q08, Q09, Q14 and Q19 (F01: BE-005). */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TicketWorkflowIT extends BaseIntegrationIT {

    private WoApi api;
    private Actor cd;
    private Actor ftA;
    private Actor ftB;

    @BeforeAll
    void createPeople(@Autowired ApplicationContext app) throws Exception {
        api = new WoApi(port, app);
        cd = api.cd();
        ftA = api.newFtWithDevice("a");
        ftB = api.newFtWithDevice("b");
    }

    @AfterAll
    void removePeople() {
        api.close();
    }

    // ---------------------------------------------------------------- Q06

    @Test
    void q06_createWithoutADueDateOrWithAPastOneIs422AndCreatesNothing() throws Exception {
        String title = "Q06-due-" + api.run;
        for (String due : List.of("", "\"dueAt\":null", "\"dueAt\":\"" + WoApi.inHours(-1) + "\"")) {
            for (String ft : List.of("", "\"ftUserId\":" + ftA.id())) {
                String extra = due + (due.isEmpty() || ft.isEmpty() ? "" : ",") + ft;
                api.create(UUID.randomUUID().toString(), title, extra).fails(422, "VALIDATION_ERROR").at("dueAt");
            }
        }
        assertThat(api.count("SELECT COUNT(*) FROM work_orders WHERE title = ?", title)).isZero();
    }

    @Test
    void q06_createWithoutAnFtStopsAtS01() throws Exception {
        JsonNode wo = api.create(UUID.randomUUID().toString(), "Q06-F1", "\"dueAt\":\"" + WoApi.inHours(2) + "\"").ok(201);
        long id = wo.path("ticketId").asLong();
        assertThat(wo.path("status").asString()).isEqualTo("WAITING_CD");
        assertThat(wo.path("version").asLong()).isEqualTo(1);
        assertThat(wo.path("assignmentNo").asLong()).isZero();
        assertThat(wo.path("ftUserId").isNull()).isTrue();
        assertThat(api.actions(id)).containsExactly("CREATED");
        assertThat(api.pushes(id)).isEmpty();
    }

    @Test
    void q06_createWithAnFtWritesS01S02AndOnePushAndTheKeyIsSafeToRepeat() throws Exception {
        String key = UUID.randomUUID().toString();
        String title = "Q06-F2-" + api.run;
        String due = "\"dueAt\":\"" + WoApi.inHours(2) + "\",\"ftUserId\":";
        JsonNode wo = api.create(key, title, due + ftA.id()).ok(201);
        long id = wo.path("ticketId").asLong();
        assertThat(wo.path("status").asString()).isEqualTo("WAITING_FT");
        assertThat(wo.path("version").asLong()).isEqualTo(2);
        assertThat(api.actions(id)).containsExactly("CREATED", "ASSIGNED");
        assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + ftA.id());
        String before = api.state(id);

        assertThat(api.create(key, title, due + ftA.id()).ok(200).path("ticketId").asLong()).isEqualTo(id);
        api.create(key, title, due + ftB.id()).fails(409, "KEY_REUSED");
        assertThat(api.state(id)).isEqualTo(before);
        assertThat(api.count("SELECT COUNT(*) FROM work_orders WHERE title = ?", title)).isEqualTo(1);
    }

    // ---------------------------------------------------------------- Q07

    @Test
    void q07_winnerOfTheAssignRaceRejectsAndTheNextAssignmentGetsANewNumber() throws Exception {
        long id = api.newTicket(null);
        CyclicBarrier start = new CyclicBarrier(2);
        Reply a;
        Reply b;
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<Reply> toA = pool.submit(() -> assignAt(start, id, ftA));
            Future<Reply> toB = pool.submit(() -> assignAt(start, id, ftB));
            a = toA.get(15, TimeUnit.SECONDS);
            b = toB.get(15, TimeUnit.SECONDS);
        }
        assertThat(List.of(a.status(), b.status())).containsExactlyInAnyOrder(200, 409);
        (a.status() == 409 ? a : b).fails(409, "VERSION_CONFLICT");
        Actor winner = a.status() == 200 ? ftA : ftB;
        Actor other = winner == ftA ? ftB : ftA;
        assertThat(api.actions(id)).containsExactly("CREATED", "ASSIGNED");

        JsonNode receipt = api.command(winner, id, "reject", 2, "\"reason\":\"Ngoài địa bàn\"").ok(200);
        assertThat(receipt.path("status").asString()).isEqualTo("WAITING_CD");
        JsonNode returned = api.detail(cd, id).ok(200);
        assertThat(returned.path("ftUserId").isNull()).isTrue();
        assertThat(returned.path("assignmentNo").asLong()).isEqualTo(1);

        JsonNode again = api.command(cd, id, "assign", 3, "\"ftUserId\":" + other.id()).ok(200);
        assertThat(again.path("assignmentNo").asLong()).isEqualTo(2);
        assertThat(again.path("ftUserId").asLong()).isEqualTo(other.id());
        assertThat(again.path("version").asLong()).isEqualTo(4);
        assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + winner.id(), "ASSIGNED:" + other.id());
        assertThat(api.jdbc.queryForList("SELECT action || ':' || assignment_no || ':' || ft_user_id || ':' || reason FROM wo_events"
                + " WHERE ticket_id = ? AND wo_version > 1 ORDER BY wo_version", String.class, id)).containsExactly(
                "ASSIGNED:1:" + winner.id() + ":", "FT_REJECTED:1:" + winner.id() + ":Ngoài địa bàn", "ASSIGNED:2:" + other.id() + ":");
    }

    private Reply assignAt(CyclicBarrier start, long id, Actor ft) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        return api.command(cd, id, "assign", 1, "\"ftUserId\":" + ft.id());
    }

    // ---------------------------------------------------------------- Q08

    @Test
    void q08_anotherFtNeverSeesTheWorkOrderInAList() throws Exception {
        long id = api.acceptedTicket(ftA);
        String before = api.state(id);
        assertThat(listed(ftA, "")).contains(id);
        assertThat(listed(ftA, "&ftUserId=" + ftA.id())).contains(id);
        JsonNode filtered = api.send("GET", "/tickets?ftUserId=" + ftA.id(), ftB, null).ok(200);
        assertThat(filtered.path("total").asLong()).isZero();
        assertThat(filtered.path("items").size()).isZero();
        assertThat(listed(ftB, "")).doesNotContain(id);
        api.detail(ftB, id).fails(404, "NOT_FOUND");
        api.askUpload(ftB, id, 3, WoApi.file("image/jpeg", 100)).fails(404, "NOT_FOUND");
        assertThat(api.state(id)).isEqualTo(before);
    }

    @Test
    void q08_theFtLosesAccessAfterReturningTheWork() throws Exception {
        long id = api.newTicket(ftA);
        assertThat(api.detail(ftA, id).ok(200).path("ticketId").asLong()).isEqualTo(id);
        api.command(ftA, id, "reject", 2, "\"reason\":\"Ngoài địa bàn\"").ok(200);
        String before = api.state(id);
        api.detail(ftA, id).fails(404, "NOT_FOUND");
        api.command(ftA, id, "accept", 3, "").fails(404, "NOT_FOUND");
        assertThat(listed(ftA, "")).doesNotContain(id);
        assertThat(api.state(id)).isEqualTo(before);
        assertThat(api.detail(cd, id).ok(200).path("events").size()).as("history kept for CD").isEqualTo(3);
    }

    private List<Long> listed(Actor who, String filter) throws Exception {
        return api.send("GET", "/tickets?size=100" + filter, who, null).ok(200).path("items").valueStream()
                .map(n -> n.path("ticketId").asLong()).toList();
    }

    // ---------------------------------------------------------------- Q09

    @Test
    void q09_pauseNeedsAReasonAndRepeatedCommandsWriteNothing() throws Exception {
        long id = api.newTicket(ftA);
        api.command(ftA, id, "accept", 2, "").ok(200);
        rejected(id, 409, "VERSION_CONFLICT", "accept", 2, "");
        rejected(id, 422, "VALIDATION_ERROR", "pause", 3, "").at("reason");
        rejected(id, 422, "VALIDATION_ERROR", "pause", 3, "\"reason\":\"   \"").at("reason");
        api.command(ftA, id, "pause", 3, "\"reason\":\"Chờ điện\"").ok(200);
        rejected(id, 409, "VERSION_CONFLICT", "pause", 3, "\"reason\":\"Chờ điện\"");
        rejected(id, 409, "INVALID_STATE", "complete", 4, "\"description\":\"Xong\"");
        api.command(ftA, id, "resume", 4, "").ok(200);
        rejected(id, 409, "VERSION_CONFLICT", "resume", 4, "");
        assertThat(api.actions(id)).containsExactly("CREATED", "ASSIGNED", "ACCEPTED", "PAUSED", "RESUMED");
        assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + ftA.id());
    }

    private Reply rejected(long id, int status, String code, String cmd, long version, String rest) throws Exception {
        String before = api.state(id);
        Reply r = api.command(ftA, id, cmd, version, rest).fails(status, code);
        assertThat(api.state(id)).as("state after " + cmd + " -> " + code).isEqualTo(before);
        return r;
    }

    // ---------------------------------------------------------------- Q14

    @Test
    void q14_approvingTwiceWithTheSameVersionClosesOnce() throws Exception {
        long id = api.submittedTicket(ftA);
        JsonNode closed = api.command(cd, id, "approve", 4, "\"decision\":\"ok\"").ok(200);
        assertThat(closed.path("status").asString()).isEqualTo("CLOSED");
        assertThat(closed.path("closedAt").isNull()).isFalse();
        String before = api.state(id);
        Reply second = api.command(cd, id, "approve", 4, "\"decision\":\"ok\"").fails(409, "VERSION_CONFLICT");
        assertThat(second.json().path("currentVersion").asLong()).isEqualTo(5);
        assertThat(api.state(id)).isEqualTo(before);
        assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + ftA.id(), "CLOSED:" + ftA.id());
        assertThat(api.actions(id)).containsOnlyOnce("APPROVED");
    }

    @Test
    void q14_failedEventWriteRollsBackTheDecisionAndSendsNoPush() throws Exception {
        for (String decision : List.of("\"decision\":\"ok\"", "\"decision\":\"not_ok\",\"reason\":\"Chụp lại\",\"ftUserId\":" + ftB.id())) {
            long id = api.submittedTicket(ftA);
            String before = api.state(id);
            // Takes the event version T11 is about to write, so that Oracle refuses the insert (UK_EVT_VER)
            api.jdbc.update("INSERT INTO wo_events (id, ticket_id, actor_id, actor_type, action, from_status, to_status, reason,"
                    + " created_at, assignment_no, ft_user_id, wo_version) SELECT seq_wo_events.NEXTVAL, ticket_id, actor_id, actor_type,"
                    + " action, from_status, to_status, reason, created_at, assignment_no, ft_user_id, 5 FROM wo_events"
                    + " WHERE ticket_id = ? AND wo_version = 4", id);
            try {
                api.command(cd, id, "approve", 4, decision).fails(500, "INTERNAL_ERROR");
            } finally {
                assertThat(api.jdbc.update("DELETE FROM wo_events WHERE ticket_id = ? AND wo_version = 5 AND action = 'COMPLETED'", id))
                        .as("only the planted event has version 5").isEqualTo(1);
            }
            assertThat(api.state(id)).as("after the failed T11 " + decision).isEqualTo(before);
            assertThat(api.command(cd, id, "approve", 4, decision).ok(200).path("version").asLong()).as("control").isEqualTo(5);
            assertThat(api.pushes(id)).hasSize(2);
        }
    }

    // ---------------------------------------------------------------- Q19

    @Test
    void q19_alarmDueDateIsSetOnceAndSurvivesOverdueReassignmentAndRework() throws Exception {
        long id = api.send("POST", "/alarms", cd, "{\"sourceSystem\":\"GNOC\",\"externalTicketId\":\"Q19-" + api.run
                + "\",\"externalAlarmId\":\"A1\",\"alarmCode\":\"POWER_FAIL\",\"targetObject\":\"BTS_HN_01\",\"severity\":\"MAJOR\","
                + "\"title\":\"Q19\"}").ok(201).path("ticketId").asLong();
        String toA = "\"ftUserId\":" + ftA.id();
        String toB = "\"ftUserId\":" + ftB.id();
        String before = api.state(id);
        api.command(cd, id, "assign", 1, toA).fails(422, "VALIDATION_ERROR").at("dueAt");
        api.command(cd, id, "assign", 1, toA + ",\"dueAt\":\"" + WoApi.inHours(-1) + "\"").fails(422, "VALIDATION_ERROR").at("dueAt");
        assertThat(api.state(id)).isEqualTo(before);

        Instant due = Instant.now().plusSeconds(2).truncatedTo(ChronoUnit.MILLIS);
        dueIs(due, api.command(cd, id, "assign", 1, toA + ",\"dueAt\":\"" + due + "\""));
        api.command(ftA, id, "reject", 2, "\"reason\":\"Ngoài địa bàn\"").ok(200);
        while (!Instant.now().isAfter(due)) {
            Thread.sleep(50);
        }
        assertThat(api.send("GET", "/tickets?overdue=true&status=WAITING_CD&sort=createdAt,desc&size=100", cd, null).ok(200)
                .path("items").valueStream().map(n -> n.path("ticketId").asLong()).toList()).as("overdue").contains(id);

        before = api.state(id);
        for (String again : List.of(due.toString(), WoApi.inHours(5))) {
            api.command(cd, id, "assign", 3, toB + ",\"dueAt\":\"" + again + "\"").fails(422, "VALIDATION_ERROR").at("dueAt");
        }
        assertThat(api.state(id)).isEqualTo(before);
        dueIs(due, api.command(cd, id, "assign", 3, toB));

        api.command(ftB, id, "pause", 4, "\"reason\":\"Chưa nhận\"").fails(409, "INVALID_STATE");
        dueIs(due, api.command(ftB, id, "accept", 4, ""));
        dueIs(due, api.command(ftB, id, "pause", 5, "\"reason\":\"Chờ điện\""));
        dueIs(due, api.command(ftB, id, "resume", 6, ""));
        dueIs(due, api.command(ftB, id, "complete", 7, "\"description\":\"Xong\""));
        dueIs(due, api.command(cd, id, "approve", 8, "\"decision\":\"not_ok\",\"reason\":\"Chụp lại\"," + toA));
        dueIs(due, api.command(ftA, id, "accept", 9, ""));
        dueIs(due, api.command(ftA, id, "complete", 10, "\"description\":\"Xong lần hai\""));
        dueIs(due, api.command(cd, id, "approve", 11, "\"decision\":\"ok\""));
        dueIs(due, api.detail(cd, id));
    }

    private static void dueIs(Instant due, Reply r) {
        assertThat(OffsetDateTime.parse(r.ok(200).path("dueAt").asString()).toInstant()).isEqualTo(due);
    }
}
