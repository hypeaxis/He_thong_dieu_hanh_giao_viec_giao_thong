package com.paul.work_order_backend.history;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.repository.WoEventRepository;
import com.paul.work_order_backend.support.AppInstance;
import com.paul.work_order_backend.support.Around;
import com.paul.work_order_backend.support.TestClock;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Reply;
import java.lang.reflect.Method;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import tools.jackson.databind.JsonNode;

/** Q33: A09 over real commands sent at chosen times (docs/wo-be/09-ALARMS-SCHEDULES.md section 2). Days are Vietnam days in the past. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HistoryRangeIT {

    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

    private final LocalDate from = LocalDate.now(VN).minusDays(6);
    private final LocalDate to = from.plusDays(1);
    private final TestClock clock = new TestClock(at(from.minusDays(1), "00:00:00"));
    private AppInstance app;
    private WoApi api;
    /** Runs once, inside A09, after it has read the work orders and before it reads their events. */
    private final AtomicReference<Callable<?>> beforeEvents = new AtomicReference<>();

    @BeforeAll
    void start() throws Exception {
        app = AppInstance.start(Map.of("app.jwt.access-token-ttl", "P30D"), clock.asBean(),
                Around.every(WoEventRepository.class, this::aroundEvents));
        api = app.api();
        api.admin();
        api.cd();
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

    @Test
    void q33_onlyTurnsAssignedBetweenTheTwoVietnamMidnightsCount() throws Exception {
        Actor ft = api.newFtWithDevice("edge");
        assignedAt(ft, from.minusDays(1), "23:59:59");
        long first = assignedAt(ft, from, "00:00:00");
        long last = assignedAt(ft, to, "23:59:59");
        long next = assignedAt(ft, to.plusDays(1), "00:00:00");

        // What happens to a counted turn afterwards still counts, but the turn opened by the rework does not
        now(to.plusDays(1), "08:00:00");
        api.command(ft, last, "accept", 2, "").ok(200);
        now(to.plusDays(1), "08:05:00");
        api.command(ft, last, "complete", 3, "\"description\":\"Xong\"").ok(200);
        now(to.plusDays(1), "09:00:00");
        api.command(api.cd(), last, "approve", 4, "\"decision\":\"not_ok\",\"reason\":\"Chụp lại\",\"ftUserId\":" + ft.id()).ok(200);

        JsonNode page = history(api.cd(), ft, from, to, "");
        assertThat(tickets(page)).as("newest assignment first").containsExactly(last, first);
        assertThat(page.path("total").asLong()).isEqualTo(2);
        JsonNode row = page.path("items").get(0);
        assertThat(row.path("attempts").size()).isEqualTo(1);
        assertThat(instant(row.path("assignedAt"))).isEqualTo(at(to, "23:59:59"));
        assertThat(instant(row.path("completedAt"))).isEqualTo(at(to.plusDays(1), "08:05:00"));
        assertThat(row.path("processingSeconds").asLong()).isEqualTo(300);
        assertThat(row.path("reworkCount").asLong()).isEqualTo(1);
        assertThat(row.path("attempts").get(0).path("reworkReason").asString()).isEqualTo("Chụp lại");
        assertThat(row.path("status").asString()).as("state of the whole work order").isEqualTo("WAITING_FT");

        assertThat(tickets(history(api.cd(), ft, from, from, ""))).containsExactly(first);
        assertThat(tickets(history(api.cd(), ft, to.plusDays(1), to.plusDays(1), ""))).as("next day").containsExactly(last, next);
    }

    @Test
    void q33_oneRowPerPageAndTheHigherIdFirstWhenAssignedAtTheSameMoment() throws Exception {
        Actor ft = api.newFtWithDevice("page");
        long older = assignedAt(ft, from, "10:00:00");
        long low = assignedAt(ft, from, "11:00:00");
        long high = assignedAt(ft, from, "11:00:00");
        assertThat(high).isGreaterThan(low);
        List<Long> expected = List.of(high, low, older);
        for (int page = 0; page < 3; page++) {
            JsonNode body = history(api.cd(), ft, from, to, "&page=" + page + "&size=1");
            assertThat(tickets(body)).as("page " + page).containsExactly(expected.get(page));
            assertThat(body.path("total").asLong()).isEqualTo(3);
        }
        JsonNode past = history(api.cd(), ft, from, to, "&page=3&size=1");
        assertThat(past.path("items").size()).isZero();
        assertThat(past.path("total").asLong()).isEqualTo(3);
    }

    @Test
    void q33_reworkIsChargedToWhoSubmittedAlsoWhenItGoesToAnotherFt() throws Exception {
        Actor a = api.newFtWithDevice("a");
        Actor b = api.newFtWithDevice("b");
        Actor c = api.newFtWithDevice("c");
        long same = twoTurns(a, b, b);
        long moved = twoTurns(a, b, c);

        JsonNode rowA = row(history(api.cd(), a, from, to, ""), same);
        assertThat(rowA.path("processingSeconds").isNull()).isTrue();
        assertThat(rowA.path("rejectionReason").asString()).isEqualTo("Ngoài địa bàn");
        assertThat(rowA.path("reworkCount").asLong()).isZero();
        assertThat(rowA.path("attempts").size()).isEqualTo(1);

        JsonNode beforeLock = history(api.cd(), b, from, to, "");
        JsonNode both = row(beforeLock, same);
        assertThat(both.path("processingSeconds").asLong()).as("600 + 420, pause included, waiting for CD not").isEqualTo(1020);
        assertThat(both.path("reworkCount").asLong()).isEqualTo(1);
        assertThat(both.path("rejectionReason").isNull()).isTrue();
        assertThat(both.path("attempts").valueStream().map(t -> t.path("assignmentNo").asLong() + ":" + t.path("processingSeconds").asLong()
                + ":" + t.path("reworkReason").asString("")).toList()).containsExactly("2:600:Cần ảnh mới", "3:420:");
        JsonNode firstTurn = row(beforeLock, moved);
        assertThat(firstTurn.path("processingSeconds").asLong()).isEqualTo(600);
        assertThat(firstTurn.path("reworkCount").asLong()).isEqualTo(1);
        assertThat(firstTurn.path("attempts").size()).isEqualTo(1);

        JsonNode ofC = history(api.cd(), c, from, to, "");
        assertThat(tickets(ofC)).containsExactly(moved);
        assertThat(row(ofC, moved).path("processingSeconds").asLong()).isEqualTo(420);
        assertThat(row(ofC, moved).path("reworkCount").asLong()).isZero();
        assertThat(ofC.toString()).doesNotContain("evidence", "getUrl", "image", "phone", "Đã sửa");

        api.jdbc.update("UPDATE app_users SET is_active = 0 WHERE id = ?", b.id());
        assertThat(history(api.cd(), b, from, to, "")).as("locked FT, asked by CD").isEqualTo(beforeLock);
        assertThat(history(api.admin(), b, from, to, "")).as("locked FT, asked by ADMIN").isEqualTo(beforeLock);
    }

    /** A returns the work, B submits in 600 s, the rework goes to {@code last}, who submits in 420 s. */
    private long twoTurns(Actor a, Actor b, Actor last) throws Exception {
        long id = assignedAt(a, from, "08:30:00");
        now(from, "08:40:00");
        api.command(a, id, "reject", 2, "\"reason\":\"Ngoài địa bàn\"").ok(200);
        now(from, "08:58:00");
        api.command(api.cd(), id, "assign", 3, "\"ftUserId\":" + b.id()).ok(200);
        now(from, "09:00:00");
        api.command(b, id, "accept", 4, "").ok(200);
        now(from, "09:02:00");
        api.command(b, id, "pause", 5, "\"reason\":\"Chờ điện\"").ok(200);
        now(from, "09:07:00");
        api.command(b, id, "resume", 6, "").ok(200);
        now(from, "09:10:00");
        api.command(b, id, "complete", 7, "\"description\":\"Đã sửa\"").ok(200);
        now(from, "09:20:00");
        api.command(api.cd(), id, "approve", 8, "\"decision\":\"not_ok\",\"reason\":\"Cần ảnh mới\",\"ftUserId\":" + last.id()).ok(200);
        now(from, "09:25:00");
        api.command(last, id, "accept", 9, "").ok(200);
        now(from, "09:32:00");
        api.command(last, id, "complete", 10, "\"description\":\"Đã sửa lần hai\"").ok(200);
        now(from, "09:35:00");
        api.command(api.cd(), id, "approve", 11, "\"decision\":\"ok\"").ok(200);
        return id;
    }

    /** BE-011: the work orders and their events come from one snapshot (section 2, step 3). */
    @Test
    void q33_aReworkCommittedWhileA09ReadsIsSeenWhollyOrNotAtAll() throws Exception {
        Actor ft = api.newFtWithDevice("snap");
        now(from, "09:00:00");
        long id = api.submittedTicket(ft);
        now(from, "10:00:00");
        AtomicReference<Reply> rework = new AtomicReference<>();
        beforeEvents.set(() -> {
            rework.set(api.command(api.cd(), id, "approve", 4,
                    "\"decision\":\"not_ok\",\"reason\":\"Chụp lại\",\"ftUserId\":" + ft.id()));
            return null;
        });

        JsonNode during = row(history(api.cd(), ft, from, to, ""), id);
        assertThat(rework.get()).as("T11 ran between the two reads").isNotNull();
        assertThat(rework.get().ok(200).path("status").asString()).isEqualTo("WAITING_FT");
        JsonNode after = row(history(api.cd(), ft, from, to, ""), id);

        assertThat(summary(during)).as("A09 overtaken by T11").isEqualTo("PENDING_APPROVAL rework=0 attempts=1");
        assertThat(summary(after)).as("A09 after T11").isEqualTo("WAITING_FT rework=1 attempts=2");
    }
    @Test
    void q33_wrongPersonOrDatesAreRefused() throws Exception {
        Actor ft = api.newFt("err");
        String days = "from=" + from + "&to=" + to;
        for (long id : List.of(999_999_999_999_999L, api.cd().id(), api.admin().id())) {
            api.send("GET", "/users/" + id + "/history?" + days, api.cd(), null).fails(404, "NOT_FOUND");
        }
        String uri = "/users/" + ft.id() + "/history?";
        for (String bad : List.of("", "from=" + from, "to=" + to, "from=&to=" + to, "from=01/02/2026&to=" + to, "from=2026-2-1&to=" + to,
                "from=2026-02-30&to=" + to, "from=" + from + "&to=" + to + "T00:00:00Z",
                "from=" + from + "&to=%2B999999999-12-31", "from=-999999999-01-01&to=" + to, "from=" + from + "&to=%2B10000-01-01",
                "from=-9999-01-01&to=" + to, "from=%20" + from + "&to=" + to)) {
            api.send("GET", uri + bad, api.cd(), null).fails(400, "BAD_REQUEST");
        }
        api.send("GET", uri + "from=" + from + "&to=9999-12-31", api.cd(), null).ok(200);
        api.send("GET", uri + "from=" + to + "&to=" + from, api.cd(), null).fails(422, "VALIDATION_ERROR");
        api.send("GET", uri + days, ft, null).fails(403, "FORBIDDEN");
        assertThat(api.send("GET", uri + days, api.admin(), null).ok(200).path("total").asLong()).as("control").isZero();
    }

    // ---------------------------------------------------------------- helpers

    private static Instant at(LocalDate day, String time) {
        return day.atTime(LocalTime.parse(time)).atZone(VN).toInstant();
    }

    private void now(LocalDate day, String time) {
        clock.set(at(day, time));
    }

    private long assignedAt(Actor ft, LocalDate day, String time) throws Exception {
        now(day, time);
        return api.newTicket(ft);
    }

    private JsonNode history(Actor who, Actor ft, LocalDate first, LocalDate last, String more) throws Exception {
        return api.send("GET", "/users/" + ft.id() + "/history?from=" + first + "&to=" + last + more, who, null).ok(200);
    }

    private static List<Long> tickets(JsonNode page) {
        return page.path("items").valueStream().map(n -> n.path("ticketId").asLong()).toList();
    }

    private static JsonNode row(JsonNode page, long ticket) {
        return page.path("items").valueStream().filter(n -> n.path("ticketId").asLong() == ticket).findFirst().orElseThrow();
    }

    private static String summary(JsonNode row) {
        return row.path("status").asString() + " rework=" + row.path("reworkCount").asLong() + " attempts=" + row.path("attempts").size();
    }

    private Object aroundEvents(Method method, Object[] args, Callable<Object> real) throws Exception {
        if (method.getName().equals("findByTicketIdInOrderByWoVersion")) {
            Callable<?> step = beforeEvents.getAndSet(null);
            if (step != null) {
                step.call();
            }
        }
        return real.call();
    }
    private static Instant instant(JsonNode n) {
        return OffsetDateTime.parse(n.asString()).toInstant();
    }
}
