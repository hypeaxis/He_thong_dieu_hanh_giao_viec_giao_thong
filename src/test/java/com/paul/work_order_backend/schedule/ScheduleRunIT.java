package com.paul.work_order_backend.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.service.schedule.ScheduleScanner;
import com.paul.work_order_backend.repository.WorkScheduleRepository;
import com.paul.work_order_backend.support.AppInstance;
import com.paul.work_order_backend.support.Around;
import com.paul.work_order_backend.support.RaceGate;
import com.paul.work_order_backend.support.TestClock;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Reply;
import com.paul.work_order_backend.entity.WoAction;
import com.paul.work_order_backend.entity.WoEvent;
import com.paul.work_order_backend.repository.WoEventRepository;
import java.lang.reflect.Method;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

/**
 * Q21, Q22 and AUD-14 (docs/wo-be/09-ALARMS-SCHEDULES.md section 3). The clock stands two hours back, the scanner is the
 * real one, but it only sees the schedules of this class: WO_IT also holds schedules of other tests.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(OutputCaptureExtension.class)
class ScheduleRunIT {

    private static final Duration FIVE_MINUTES = Duration.ofMinutes(5);

    /** The slot every schedule here waits for first; cron is every five minutes. */
    private final Instant slot = Instant.ofEpochSecond(Instant.now().getEpochSecond() / 300 * 300).minus(Duration.ofHours(2));
    private final Instant created = slot.minus(Duration.ofMinutes(3));
    private final TestClock clock = new TestClock(created);
    private final Set<Long> mine = ConcurrentHashMap.newKeySet();
    private volatile CyclicBarrier scannersMeet;
    /** Runs before the second time the scanner locks a schedule. */
    private volatile Runnable beforeSecondLock;
    private final AtomicInteger locks = new AtomicInteger();
    private volatile boolean assignmentEventFails;

    private AppInstance app;
    private WoApi api;
    private ScheduleScanner scanner;
    private Actor ft;

    @BeforeAll
    void start() throws Exception {
        app = AppInstance.start(Map.of(), clock.asBean(), Around.every(WorkScheduleRepository.class, this::aroundSchedules),
                Around.every(WoEventRepository.class, this::aroundEvents));
        api = app.api();
        scanner = app.bean(ScheduleScanner.class);
        api.admin();
        api.cd();
        ft = api.newFtWithDevice("a");
    }

    @AfterEach
    void removeFaultsAndSchedules() {
        scannersMeet = null;
        beforeSecondLock = null;
        assignmentEventFails = false;
        clock.set(created);
        for (Long id : mine) {
            api.jdbc.update("UPDATE schedules SET is_active = 0, next_run_at = NULL WHERE id = ?", id);
        }
        mine.clear();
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

    private Object aroundSchedules(Method method, Object[] args, Callable<Object> real) throws Exception {
        if (method.getName().equals("findDueIds")) {
            List<Long> due = new ArrayList<>();
            for (Object id : (List<?>) real.call()) {
                if (mine.contains((Long) id)) {
                    due.add((Long) id);
                }
            }
            CyclicBarrier meeting = scannersMeet;
            if (meeting != null) {
                meeting.await(5, TimeUnit.SECONDS);
            }
            return due;
        }
        Runnable action = beforeSecondLock;
        if (action != null && method.getName().equals("lockById") && locks.incrementAndGet() == 2) {
            action.run();
        }
        return real.call();
    }

    /** Gives S02 the version of S01, so that Oracle itself refuses it (UK_EVT_VER). */
    private Object aroundEvents(Method method, Object[] args, Callable<Object> real) throws Exception {
        if (assignmentEventFails && method.getName().equals("saveAndFlush") && ((WoEvent) args[0]).getAction() == WoAction.ASSIGNED) {
            ((WoEvent) args[0]).setWoVersion(1);
        }
        return real.call();
    }

    // ---------------------------------------------------------------- Q21

    @Test
    void q21_wrongFtDurationOrCronIs422AndSavesNothing() throws Exception {
        Actor locked = api.newFt("locked21");
        api.jdbc.update("UPDATE app_users SET is_active = 0 WHERE id = ?", locked.id());
        String title = "Q21-" + api.run;
        String good = "\"cronExpr\":\"0 */5 * * * *\"";
        refused(title, null, 60, good, "VALIDATION_ERROR", "ftUserId");
        refused(title, "null", 60, good, "VALIDATION_ERROR", "ftUserId");
        refused(title, "999999999999999", 60, good, "INVALID_FT", "ftUserId");
        refused(title, "" + api.cd().id(), 60, good, "INVALID_FT", "ftUserId");
        refused(title, "" + locked.id(), 60, good, "INVALID_FT", "ftUserId");
        refused(title, "" + ft.id(), 0, good, "VALIDATION_ERROR", "durationMinutes");
        refused(title, "" + ft.id(), 525_601, good, "VALIDATION_ERROR", "durationMinutes");
        for (String cron : List.of("bad", "*/5 * * * *", "0 61 * * * *", "0 0 0 31 2 *")) {
            refused(title, "" + ft.id(), 60, "\"cronExpr\":\"" + cron + "\"", "INVALID_CRON", "cronExpr");
        }
        assertThat(api.count("SELECT COUNT(*) FROM schedules WHERE title = ?", title)).isZero();
        // Control: the two ends of the range are allowed
        assertThat(schedule(ft, 1).path("version").asLong()).isEqualTo(1);
        assertThat(schedule(ft, 525_600).path("durationMinutes").asLong()).isEqualTo(525_600);
    }

    private void refused(String title, String ftId, int minutes, String cron, String code, String field) throws Exception {
        api.send("POST", "/schedules", api.admin(), "{\"title\":\"" + title + "\",\"priority\":\"P3\","
                + (ftId == null ? "" : "\"ftUserId\":" + ftId + ",") + "\"durationMinutes\":" + minutes + "," + cron
                + ",\"isActive\":true}").fails(422, code).at(field);
    }

    @Test
    void q21_runNowOnASwitchedOffScheduleCreatesOneWorkOrderPerKey() throws Exception {
        long id = schedule(ft, 60).path("id").asLong();
        long other = schedule(ft, 60).path("id").asLong();
        api.send("PATCH", "/schedules/" + id, api.admin(), "{\"expectedVersion\":1,\"isActive\":false}").ok(200);
        clock.set(slot.plusSeconds(30));
        String key = UUID.randomUUID().toString();
        JsonNode wo = runNow(id, key).ok(201);
        long ticket = wo.path("ticketId").asLong();
        assertThat(wo.path("source").asString()).isEqualTo("SCHEDULED");
        assertThat(wo.path("scheduleId").asLong()).isEqualTo(id);
        assertThat(wo.path("scheduledAt").isNull()).isTrue();
        assertThat(wo.path("status").asString() + wo.path("version").asLong()).isEqualTo("WAITING_FT2");
        assertThat(instant(wo.path("dueAt"))).isEqualTo(slot.plusSeconds(30).plus(Duration.ofHours(1)));
        assertThat(events(ticket)).containsExactly("CREATED:SYSTEM::", "ASSIGNED:SYSTEM::");
        assertThat(api.pushes(ticket)).containsExactly("ASSIGNED:" + ft.id());

        clock.set(slot.plusSeconds(90));
        assertThat(runNow(id, key).ok(200).path("ticketId").asLong()).isEqualTo(ticket);
        runNow(other, key).fails(409, "KEY_REUSED");
        assertThat(tickets(id)).hasSize(1);
        assertThat(tickets(other)).isEmpty();
        assertThat(api.pushes(ticket)).hasSize(1);
        assertThat(row(id)).as("L04 leaves the schedule alone").isEqualTo("0||2");
    }

    // ---------------------------------------------------------------- Q22

    /** Both scanners have read the same due ID before either locks it, while ADMIN presses run-now. */
    @Test
    void q22_twoScannersAndRunNowMakeOneCatchUpAndOneManualWorkOrder() throws Exception {
        for (int round = 0; round < 10; round++) {
            clock.set(created);
            JsonNode s = schedule(ft, 60);
            long id = s.path("id").asLong();
            assertThat(instant(s.path("nextRunAt"))).isEqualTo(slot);
            Instant now = slot.plus(Duration.ofMinutes(16)); // slots 0, 5, 10 and 15 were missed
            clock.set(now);
            scannersMeet = new CyclicBarrier(2);
            List<Integer> made = RaceGate.together(List.of(() -> scanner.scanOnce(), () -> scanner.scanOnce(),
                    () -> runNow(id, UUID.randomUUID().toString()).status()));
            scannersMeet = null;
            assertThat(made.get(0) + made.get(1)).as("round " + round).isEqualTo(1);
            assertThat(made.get(2)).isEqualTo(201);
            assertThat(tickets(id)).as("oldest slot and run-now").containsExactlyInAnyOrder(slot.toString(), "none");
            assertThat(row(id)).isEqualTo("1|" + slot.plus(Duration.ofMinutes(20)) + "|2");
            for (Long ticket : ticketIds(id)) {
                JsonNode wo = api.detail(api.cd(), ticket).ok(200);
                assertThat(instant(wo.path("dueAt"))).as("creation time plus 60 minutes").isEqualTo(now.plus(Duration.ofHours(1)));
                assertThat(events(ticket)).containsExactly("CREATED:SYSTEM::", "ASSIGNED:SYSTEM::");
                assertThat(api.pushes(ticket)).containsExactly("ASSIGNED:" + ft.id());
            }
            assertThat(scanner.scanOnce()).as("nothing left to catch up").isZero();
            mine.remove(id);
            api.jdbc.update("UPDATE schedules SET is_active = 0, next_run_at = NULL WHERE id = ?", id);
        }
    }

    @Test
    void q22_lockedFtLeavesTheWorkToCdAndTheScheduleCanStillBeSwitchedOff() throws Exception {
        Actor gone = api.newFtWithDevice("gone");
        long id = schedule(gone, 30).path("id").asLong();
        api.jdbc.update("UPDATE app_users SET is_active = 0 WHERE id = ?", gone.id());
        clock.set(slot);
        assertThat(scanner.scanOnce()).isEqualTo(1);
        long byHand = runNow(id, UUID.randomUUID().toString()).ok(201).path("ticketId").asLong();
        assertThat(tickets(id)).containsExactlyInAnyOrder(slot.toString(), "none");
        assertThat(ticketIds(id)).contains(byHand);
        for (Long ticket : ticketIds(id)) {
            JsonNode wo = api.detail(api.cd(), ticket).ok(200);
            assertThat(wo.path("status").asString() + wo.path("version").asLong()).isEqualTo("WAITING_CD1");
            assertThat(wo.path("assignmentNo").asLong()).isZero();
            assertThat(wo.path("ftUserId").isNull()).isTrue();
            assertThat(instant(wo.path("dueAt"))).isEqualTo(slot.plus(Duration.ofMinutes(30)));
            assertThat(events(ticket)).containsExactly("CREATED:SYSTEM::SCHEDULE_FT_INACTIVE");
            assertThat(api.pushes(ticket)).isEmpty();
        }
        assertThat(row(id)).isEqualTo("1|" + slot.plus(FIVE_MINUTES) + "|2");
        api.send("PATCH", "/schedules/" + id, api.admin(), "{\"expectedVersion\":2,\"isActive\":false,\"title\":\"X\"}")
                .fails(422, "INVALID_FT").at("ftUserId");
        api.send("PATCH", "/schedules/" + id, api.admin(), "{\"expectedVersion\":2,\"isActive\":false}").ok(200);
        assertThat(row(id)).isEqualTo("0||3");
    }

    /** The slot is due but not scanned yet: only a new cron may move it. */
    @Test
    void l03_editingADueScheduleKeepsItsSlotUnlessTheCronChanges() throws Exception {
        long id = schedule(ft, 60).path("id").asLong();
        long moved = schedule(ft, 60).path("id").asLong();
        clock.set(slot.plusSeconds(5));
        api.send("PATCH", "/schedules/" + id, api.admin(), "{\"expectedVersion\":1,\"title\":\"Tên mới\","
                + "\"cronExpr\":\"0 */5 * * * *\",\"isActive\":true}").ok(200);
        assertThat(row(id)).isEqualTo("1|" + slot + "|2");
        api.send("PATCH", "/schedules/" + moved, api.admin(), "{\"expectedVersion\":1,\"cronExpr\":\"0 */10 * * * *\"}").ok(200);
        assertThat(tickets(moved)).isEmpty();

        assertThat(scanner.scanOnce()).as("only the schedule that kept its slot").isEqualTo(1);
        assertThat(tickets(id)).containsExactly(slot.toString());
        assertThat(row(id)).isEqualTo("1|" + slot.plus(FIVE_MINUTES) + "|3");
        assertThat(tickets(moved)).isEmpty();
    }

    @Test
    void q22_ftWithoutATokenIsStillAssignedAndTheLogSaysNoTarget(CapturedOutput output) throws Exception {
        Actor silent = api.newFt("silent");
        api.send("POST", "/devices", silent, "{\"deviceId\":\"" + api.device("silent") + "\",\"deviceName\":\"IT\","
                + "\"platform\":\"ANDROID\",\"pushToken\":null,\"registrationSeq\":1}").ok(200);
        long id = schedule(silent, 60).path("id").asLong();
        clock.set(slot);
        assertThat(scanner.scanOnce()).isEqualTo(1);
        long ticket = ticketIds(id).getFirst();
        JsonNode wo = api.detail(api.cd(), ticket).ok(200);
        assertThat(wo.path("status").asString() + wo.path("version").asLong()).isEqualTo("WAITING_FT2");
        assertThat(wo.path("ftUserId").asLong()).isEqualTo(silent.id());
        assertThat(api.pushes(ticket)).isEmpty();
        assertThat(output.getAll().lines().filter(l -> l.contains("PUSH_DELIVERY") && l.contains("ticketId=" + ticket + " ")).toList())
                .hasSize(1).first().asString().contains("outcome=NO_TARGET", "type=ASSIGNED", "userId=" + silent.id());
    }

    // ---------------------------------------------------------------- AUD-14

    /** The work order of the slot exists, yet the schedule still points at the slot. */
    @Test
    void aud14_slotThatAlreadyHasItsWorkOrderIsSkippedOnce() throws Exception {
        long id = scheduleStuckAtItsSlot();
        Instant later = slot.plus(FIVE_MINUTES);
        clock.set(later.minusSeconds(60));
        long other = schedule(ft, 60).path("id").asLong();
        clock.set(later.plusSeconds(30));
        long pushes = api.deliveriesTo(ft).size();

        assertThat(scanner.scanOnce()).as("only the other schedule makes a work order").isEqualTo(1);
        assertThat(tickets(other)).containsExactly(later.toString());
        assertThat(tickets(id)).containsExactly(slot.toString());
        assertThat(row(id)).isEqualTo("1|" + later.plus(FIVE_MINUTES) + "|3");

        assertThat(scanner.scanOnce()).as("second scan").isZero();
        assertThat(row(id)).isEqualTo("1|" + later.plus(FIVE_MINUTES) + "|3");
        assertThat(tickets(id)).hasSize(1);
        assertThat(api.deliveriesTo(ft)).as("push of the other schedule only").hasSize((int) pushes + 1);

        clock.set(later.plus(FIVE_MINUTES));
        assertThat(scanner.scanOnce()).as("both go on as usual").isEqualTo(2);
        assertThat(tickets(id)).containsExactlyInAnyOrder(slot.toString(), later.plus(FIVE_MINUTES).toString());
    }

    /** ADMIN moves the schedule to another time after the failed attempt: the skip must not write over that. */
    @Test
    void aud14_skipLeavesAScheduleThatChangedMeanwhileAlone() throws Exception {
        long id = scheduleStuckAtItsSlot();
        locks.set(0);
        beforeSecondLock = () -> api.jdbc.update(
                "UPDATE schedules SET next_run_at = next_run_at + INTERVAL '30' MINUTE, version = version + 1 WHERE id = ?", id);
        assertThat(scanner.scanOnce()).isZero();
        assertThat(locks.get()).as("the slot was checked again under a lock").isEqualTo(2);
        assertThat(row(id)).isEqualTo("1|" + slot.plus(Duration.ofMinutes(30)) + "|3");
    }

    /** Another unique key refuses the write: the slot is not lost, and the other schedules go on. */
    @Test
    void aud14_otherErrorsKeepTheSlot() throws Exception {
        long id = schedule(ft, 60).path("id").asLong();
        Actor gone = api.newFt("gone14");
        long other = schedule(gone, 60).path("id").asLong();
        api.jdbc.update("UPDATE app_users SET is_active = 0 WHERE id = ?", gone.id());
        String before = row(id);
        clock.set(slot);
        long pushes = api.deliveriesTo(ft).size();
        assignmentEventFails = true;
        assertThat(scanner.scanOnce()).as("the schedule without an S02").isEqualTo(1);
        assertThat(row(id)).isEqualTo(before);
        assertThat(tickets(id)).isEmpty();
        assertThat(tickets(other)).containsExactly(slot.toString());
        assertThat(api.deliveriesTo(ft)).hasSize((int) pushes);

        assignmentEventFails = false;
        assertThat(scanner.scanOnce()).isEqualTo(1);
        assertThat(tickets(id)).containsExactly(slot.toString());
        assertThat(row(id)).isEqualTo("1|" + slot.plus(FIVE_MINUTES) + "|2");
    }

    /** Version 2, one work order at the slot, clock at the slot. */
    private long scheduleStuckAtItsSlot() throws Exception {
        long id = schedule(ft, 60).path("id").asLong();
        clock.set(slot);
        assertThat(scanner.scanOnce()).isEqualTo(1);
        api.jdbc.update("UPDATE schedules SET next_run_at = (SELECT scheduled_at FROM work_orders WHERE schedule_id = ?) WHERE id = ?", id, id);
        assertThat(row(id)).isEqualTo("1|" + slot + "|2");
        return id;
    }

    // ---------------------------------------------------------------- helpers

    private JsonNode schedule(Actor worker, int minutes) throws Exception {
        JsonNode s = api.send("POST", "/schedules", api.admin(), "{\"title\":\"IT lịch " + api.run + "\",\"priority\":\"P3\",\"ftUserId\":"
                + worker.id() + ",\"durationMinutes\":" + minutes + ",\"cronExpr\":\"0 */5 * * * *\",\"isActive\":true}").ok(201);
        mine.add(s.path("id").asLong());
        return s;
    }

    private Reply runNow(long id, String key) throws Exception {
        return api.send("POST", "/schedules/" + id + "/run-now", api.admin(), "{}", "Idempotency-Key", key);
    }

    /** "isActive|nextRunAt|version". */
    private String row(long id) {
        return api.jdbc.queryForObject("SELECT is_active, next_run_at, version FROM schedules WHERE id = ?", (rs, n) -> rs.getInt(1) + "|"
                + (rs.getObject(2) == null ? "" : rs.getObject(2, OffsetDateTime.class).toInstant()) + "|" + rs.getLong(3), id);
    }

    /** The slot of each work order of the schedule, "none" for run-now. */
    private List<String> tickets(long id) {
        return api.jdbc.query("SELECT scheduled_at FROM work_orders WHERE schedule_id = ? ORDER BY id", (rs, n) ->
                rs.getObject(1) == null ? "none" : rs.getObject(1, OffsetDateTime.class).toInstant().toString(), id);
    }

    private List<Long> ticketIds(long id) {
        return api.jdbc.queryForList("SELECT id FROM work_orders WHERE schedule_id = ? ORDER BY id", Long.class, id);
    }

    /** "action:actorType:actorId:reason". */
    private List<String> events(long ticket) {
        return api.jdbc.queryForList("SELECT action || ':' || actor_type || ':' || actor_id || ':' || reason FROM wo_events"
                + " WHERE ticket_id = ? ORDER BY wo_version", String.class, ticket);
    }

    private static Instant instant(JsonNode n) {
        return OffsetDateTime.parse(n.asString()).toInstant();
    }
}
