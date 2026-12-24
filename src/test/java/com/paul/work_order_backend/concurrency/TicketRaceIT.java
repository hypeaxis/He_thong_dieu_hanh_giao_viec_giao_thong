package com.paul.work_order_backend.concurrency;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.AppInstance;
import com.paul.work_order_backend.support.Around;
import com.paul.work_order_backend.support.RaceGate;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Reply;
import com.paul.work_order_backend.entity.WoAction;
import com.paul.work_order_backend.entity.WoEvent;
import com.paul.work_order_backend.repository.WoEventRepository;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import tools.jackson.databind.JsonNode;

/**
 * Q07, Q20, Q27 and Q28 with a fixed order (docs/wo-be/12-TEST-PLAN.md section 4). RaceGate keeps the row lock of the first
 * request until the second one asks for it, so every round is a real conflict and its winner is known.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class TicketRaceIT {

    private static final int ROUNDS = 10;

    private final RaceGate gate = new RaceGate();
    private volatile boolean assignmentEventFails;
    private AppInstance app;
    private WoApi api;
    private Actor cd;
    private Actor ftA;
    private Actor ftB;

    @BeforeAll
    void start() throws Exception {
        app = AppInstance.start(Map.of(), gate.asBean(), Around.every(WoEventRepository.class, this::aroundEvents));
        api = app.api();
        cd = api.cd();
        ftA = api.newFtWithDevice("a");
        ftB = api.newFtWithDevice("b");
    }

    @AfterAll
    void stop() {
        if (api != null) {
            api.close();
        }
        if (app != null) {
            app.close();
        }
    }

    /** Gives S02 the version of S01, so that Oracle itself refuses it (UK_EVT_VER). */
    private Object aroundEvents(Method method, Object[] args, Callable<Object> real) throws Exception {
        if (assignmentEventFails && method.getName().equals("saveAndFlush") && ((WoEvent) args[0]).getAction() == WoAction.ASSIGNED) {
            ((WoEvent) args[0]).setWoVersion(1);
        }
        return real.call();
    }

    /** Sends both commands with the same version; the first must win, the second must get 409. */
    private JsonNode firstWins(long id, long version, Actor who, String cmd, String first, String second) throws Exception {
        List<Reply> r = gate.run(List.of(() -> api.command(who, id, cmd, version, first, RaceGate.HEADER, RaceGate.FIRST),
                () -> api.command(who, id, cmd, version, second, RaceGate.HEADER, RaceGate.SECOND)));
        JsonNode won = r.get(0).ok(200);
        Reply lost = r.get(1).fails(409, "VERSION_CONFLICT");
        assertThat(lost.json().path("currentVersion").asLong()).isEqualTo(version + 1);
        return won;
    }

    // ---------------------------------------------------------------- Q07

    @Test
    void q07_theLoserOfTwoAssignmentsWritesNothingAndOnlyTheWinnerIsNotified() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            Actor winner = round % 2 == 0 ? ftA : ftB;
            Actor loser = winner == ftA ? ftB : ftA;
            long id = api.newTicket(null);
            JsonNode won = firstWins(id, 1, cd, "assign", "\"ftUserId\":" + winner.id(), "\"ftUserId\":" + loser.id());
            assertThat(won.path("ftUserId").asLong()).isEqualTo(winner.id());
            assertThat(api.state(id)).startsWith("2|WAITING_FT|1|" + winner.id() + "|").endsWith("|2|0|1");
            assertThat(api.actions(id)).containsExactly("CREATED", "ASSIGNED");
            assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + winner.id());
        }
    }

    // ---------------------------------------------------------------- Q20

    @Test
    void q20_approvalThatGetsTheLockFirstWins() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            long id = api.submittedTicket(ftA);
            assertThat(firstWins(id, 4, cd, "approve", ok(), notOk()).path("status").asString()).isEqualTo("CLOSED");
            assertDecidedOnce(id, "5|CLOSED|1|" + ftA.id() + "|", "APPROVED", "CLOSED:" + ftA.id());
        }
    }

    @Test
    void q20_reworkThatGetsTheLockFirstWins() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            long id = api.submittedTicket(ftA);
            assertThat(firstWins(id, 4, cd, "approve", notOk(), ok()).path("status").asString()).isEqualTo("WAITING_FT");
            assertDecidedOnce(id, "5|WAITING_FT|2|" + ftB.id() + "|", "REASSIGNED", "REASSIGNED:" + ftB.id());
        }
    }

    private static String ok() {
        return "\"decision\":\"ok\"";
    }

    private String notOk() {
        return "\"decision\":\"not_ok\",\"reason\":\"Làm lại\",\"ftUserId\":" + ftB.id();
    }

    private void assertDecidedOnce(long id, String row, String action, String push) throws Exception {
        assertThat(api.state(id)).startsWith(row).endsWith("|5|1|2");
        assertThat(api.actions(id)).containsExactly("CREATED", "ASSIGNED", "ACCEPTED", "COMPLETED", action);
        assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + ftA.id(), push);
        JsonNode evidences = api.detail(cd, id).ok(200).path("evidences");
        assertThat(evidences.size()).isEqualTo(1);
        assertThat(evidences.get(0).path("description").asString()).isEqualTo("Đã đo điện áp");
        assertThat(evidences.get(0).path("submittedBy").asLong()).isEqualTo(ftA.id());
    }

    // ---------------------------------------------------------------- Q27

    /** Both requests have looked for the key and found nothing, so UK_WO_CREATE decides. */
    @Test
    void q27_twoCreatesWithTheSameKeyMakeOneWorkOrder() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            String key = UUID.randomUUID().toString();
            String title = "Q27-" + round + "-" + api.run;
            String body = "\"dueAt\":\"" + WoApi.inHours(5) + "\",\"ftUserId\":" + ftA.id();
            Callable<Reply> create = () -> api.create(key, title, body, RaceGate.HEADER, RaceGate.MEET);
            List<Reply> r = gate.run(List.of(create, create));
            assertThat(r).extracting(Reply::status).as(title).containsExactlyInAnyOrder(201, 200);
            long id = r.get(0).json().path("ticketId").asLong();
            assertThat(r.get(1).json().path("ticketId").asLong()).isEqualTo(id);
            api.create(key, title, body + ",\"description\":\"Khác\"").fails(409, "KEY_REUSED");
            assertThat(api.count("SELECT COUNT(*) FROM work_orders WHERE title = ?", title)).isEqualTo(1);
            assertThat(api.actions(id)).containsExactly("CREATED", "ASSIGNED");
            assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + ftA.id());
        }
    }

    @Test
    void q27_failedS02LeavesNoWorkOrderNoS01AndNoPush() throws Exception {
        Actor ft = api.newFtWithDevice("s02");
        String key = UUID.randomUUID().toString();
        String title = "Q27-s02-" + api.run;
        String body = "\"dueAt\":\"" + WoApi.inHours(5) + "\",\"ftUserId\":" + ft.id();
        long events = api.count("SELECT COUNT(*) FROM wo_events");
        assignmentEventFails = true;
        try {
            api.create(key, title, body).fails(500, "INTERNAL_ERROR");
        } finally {
            assignmentEventFails = false;
        }
        assertThat(api.count("SELECT COUNT(*) FROM work_orders WHERE title = ?", title)).isZero();
        assertThat(api.count("SELECT COUNT(*) FROM wo_events")).as("S01 is gone too").isEqualTo(events);
        assertThat(api.deliveriesTo(ft)).isEmpty();
        // The key was not used up by the failed attempt
        long id = api.create(key, title, body).ok(201).path("ticketId").asLong();
        assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + ft.id());
    }

    // ---------------------------------------------------------------- Q28

    /** Both T10 have finished preparing real images before either writes; the loser then cleans up after itself. */
    @Test
    void q28_twoSubmitsWithRealImagesKeepOneEvidenceAndItsImage() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            byte[] mine = WoApi.image("jpg", 320 + round, 240);
            byte[] late = WoApi.image("jpg", 200, 100 + round);
            long id = api.acceptedTicket(ftA);
            String first = "\"description\":\"Thắng\"," + WoApi.keys(api.upload(ftA, id, 3, mine));
            String second = "\"description\":\"Thua\"," + WoApi.keys(api.upload(ftA, id, 3, late));
            assertThat(firstWins(id, 3, ftA, "complete", first, second).path("status").asString()).isEqualTo("PENDING_APPROVAL");
            assertThat(api.state(id)).startsWith("4|PENDING_APPROVAL|1|").endsWith("|4|1|1");
            assertThat(api.actions(id)).containsExactly("CREATED", "ASSIGNED", "ACCEPTED", "COMPLETED");
            JsonNode evidence = api.detail(cd, id).ok(200).path("evidences").get(0);
            assertThat(evidence.path("description").asString()).isEqualTo("Thắng");
            assertThat(evidence.path("images").size()).isEqualTo(1);
            assertThat(api.get(evidence.path("images").get(0).path("getUrl").asString()).body()).as("image of the winner").isEqualTo(mine);
        }
    }

    /** The branch of test plan Q18/Q28 (E25): another alarm of the same ticket arrives between PUT and T10. */
    @Test
    void q28_alarmAfterThePutMakesTheOldVersionStaleAndASecondUploadSucceeds() throws Exception {
        String ticket = "E25-" + api.run;
        byte[] jpeg = WoApi.image("jpg", 320, 240);
        long id = api.alarm("GNOC", ticket, "A1", "MAJOR").ok(201).path("ticketId").asLong();
        api.command(cd, id, "assign", 1, "\"ftUserId\":" + ftA.id() + ",\"dueAt\":\"" + WoApi.inHours(5) + "\"").ok(200);
        api.command(ftA, id, "accept", 2, "").ok(200);
        String oldKey = api.upload(ftA, id, 3, jpeg);

        JsonNode raised = api.alarm("GNOC", ticket, "A2", "CRITICAL").ok(200);
        assertThat(raised.path("version").asLong()).isEqualTo(4);
        assertThat(raised.path("status").asString()).isEqualTo("IN_PROGRESS");
        String before = api.state(id);
        Reply stale = api.command(ftA, id, "complete", 3, WoApi.keys(oldKey)).fails(409, "VERSION_CONFLICT");
        assertThat(stale.json().path("currentVersion").asLong()).isEqualTo(4);
        assertThat(api.state(id)).as("no evidence, event or push").isEqualTo(before);

        JsonNode reread = api.detail(ftA, id).ok(200);
        assertThat(reread.path("ftUserId").asLong()).isEqualTo(ftA.id());
        assertThat(reread.path("assignmentNo").asLong()).isEqualTo(1);
        assertThat(api.command(ftA, id, "complete", 4, WoApi.keys(api.upload(ftA, id, 4, jpeg))).ok(200).path("version").asLong()).isEqualTo(5);
        assertThat(api.state(id)).startsWith("5|PENDING_APPROVAL|1|").endsWith("|4|1|1");
        assertThat(api.actions(id)).containsExactly("CREATED", "ASSIGNED", "ACCEPTED", "COMPLETED");
        assertThat(api.get(api.detail(cd, id).ok(200).path("evidences").get(0).path("images").get(0).path("getUrl").asString()).body())
                .isEqualTo(jpeg);
    }
}
