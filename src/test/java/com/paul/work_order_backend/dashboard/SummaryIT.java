package com.paul.work_order_backend.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.AppInstance;
import com.paul.work_order_backend.support.TestClock;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import tools.jackson.databind.JsonNode;

/** Q23 and Q34: D01 against T02, and both against Oracle. WO_IT is not empty, so counts are compared before and after. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SummaryIT {

    /** "Now" of every count; work orders are made one hour earlier. */
    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private final Instant creation = now.minus(Duration.ofHours(1));
    private final TestClock clock = new TestClock(creation);
    private AppInstance app;
    private WoApi api;
    private Actor ft;

    @BeforeAll
    void start() throws Exception {
        app = AppInstance.start(Map.of(), clock.asBean());
        api = app.api();
        api.cd();
        ft = api.newFtWithDevice("a");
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

    // ---------------------------------------------------------------- Q34

    @Test
    void q34_onlyOpenWorkPastItsDueDateIsOverdue() throws Exception {
        clock.set(now);
        long before = summary().path("overdue").asLong();
        assertThat(overdueTotal("")).isEqualTo(before);

        clock.set(creation);
        Map<Long, Boolean> overdue = new LinkedHashMap<>();
        overdue.put(due(now.minusSeconds(60), null), true);
        overdue.put(due(now.minus(1, ChronoUnit.MICROS), ft), true);
        overdue.put(due(now, null), false);
        overdue.put(due(now, ft), false);
        overdue.put(due(now.plus(1, ChronoUnit.MICROS), ft), false);
        overdue.put(due(now.plusSeconds(60), null), false);
        overdue.put(api.alarm("GNOC", "Q34-" + api.run, "A1", "MAJOR").ok(201).path("ticketId").asLong(), false);
        overdue.put(closed(due(now.minusSeconds(60), ft)), false);
        overdue.put(rejected(due(now.minusSeconds(60), null)), false);
        overdue.put(paused(due(now.minusSeconds(60), ft)), true);

        clock.set(now);
        for (Map.Entry<Long, Boolean> wo : overdue.entrySet()) {
            JsonNode shown = api.detail(api.cd(), wo.getKey()).ok(200);
            assertThat(overdueTotal("&woCode=" + shown.path("woCode").asString()))
                    .as("due %s, %s, now %s", shown.path("dueAt"), shown.path("status"), now).isEqualTo(wo.getValue() ? 1 : 0);
        }
        assertThat(summary().path("overdue").asLong()).as("D01").isEqualTo(before + 3);
        assertThat(overdueTotal("")).as("T02").isEqualTo(before + 3);
        assertThat(overdueTotal("&ftUserId=" + ft.id())).isEqualTo(2);
    }

    private long overdueTotal(String filter) throws Exception {
        return total(api.cd(), "?overdue=true" + filter);
    }

    // ---------------------------------------------------------------- Q23

    @Test
    void q23_oneWorkOrderInEachStateMovesEachCountByOne() throws Exception {
        clock.set(now);
        JsonNode before = summary();
        makeOneInEachState();
        clock.set(now);
        JsonNode after = summary();
        for (String state : STATES) {
            assertThat(moved(before, after, "byStatus", state)).as(state).isEqualTo(1);
        }
        assertThat(List.of(moved(before, after, "byPriority", "P1"), moved(before, after, "byPriority", "P2"),
                moved(before, after, "byPriority", "P3"), moved(before, after, "byPriority", "P4"))).containsExactly(0L, 6L, 1L, 0L);
        assertThat(List.of(moved(before, after, "bySource", "ALARM"), moved(before, after, "bySource", "MANUAL"),
                moved(before, after, "bySource", "SCHEDULED"))).containsExactly(1L, 6L, 0L);
        assertThat(after.path("total").asLong() - before.path("total").asLong()).isEqualTo(7);
        assertThat(after.path("cdQueue").asLong() - before.path("cdQueue").asLong()).as("WAITING_CD and PENDING_APPROVAL").isEqualTo(2);
        assertThat(after.path("overdue").asLong()).isEqualTo(before.path("overdue").asLong());
    }

    @Test
    void q23_everyCountOfD01IsTheTotalOfT02AndEveryFilterMatchesOracle() throws Exception {
        makeOneInEachState();
        clock.set(now);
        JsonNode d01 = summary();
        assertThat(d01.path("total").asLong()).isEqualTo(total(api.cd(), ""));
        assertThat(d01.path("overdue").asLong()).isEqualTo(overdueTotal(""));
        assertThat(d01.path("cdQueue").asLong()).isEqualTo(total(api.cd(), "?status=WAITING_CD,PENDING_APPROVAL"));
        groupMatches(d01, "byStatus", "status", STATES);
        groupMatches(d01, "byPriority", "priority", List.of("P1", "P2", "P3", "P4"));
        groupMatches(d01, "bySource", "source", List.of("ALARM", "MANUAL", "SCHEDULED"));

        long mine = due(now.plusSeconds(60), ft);
        String code = api.detail(ft, mine).ok(200).path("woCode").asString();
        assertThat(ids("?woCode=" + code.toLowerCase())).as("part of the code, any case").containsExactly(mine);
        assertThat(total(api.cd(), "?woCode=00")).isEqualTo(oracle("wo_code LIKE '%00%'"));
        assertThat(total(api.cd(), "?ftUserId=" + ft.id())).isEqualTo(oracle("ft_user_id = " + ft.id())).isPositive();
        assertThat(total(api.cd(), "?status=IN_PROGRESS,PAUSED&source=MANUAL&priority=P2&ftUserId=" + ft.id())).isEqualTo(
                oracle("status IN ('IN_PROGRESS','PAUSED') AND source = 'MANUAL' AND priority = 'P2' AND ft_user_id = " + ft.id())).isPositive();
        assertThat(total(ft, "")).as("an FT only counts their own").isEqualTo(oracle("ft_user_id = " + ft.id()));
        assertThat(total(ft, "?status=WAITING_CD")).isZero();
    }

    private void groupMatches(JsonNode d01, String group, String filter, List<String> keys) throws Exception {
        assertThat(d01.path(group).propertyNames()).containsExactlyInAnyOrderElementsOf(keys);
        long sum = 0;
        for (String key : keys) {
            long counted = d01.path(group).path(key).asLong();
            sum += counted;
            assertThat(counted).as(group + "." + key).isEqualTo(total(api.cd(), "?" + filter + "=" + key))
                    .isEqualTo(oracle(filter + " = '" + key + "'"));
        }
        assertThat(sum).as("sum of " + group).isEqualTo(d01.path("total").asLong());
    }

    @Test
    void q23_emptyPagesKeepTheTotal() throws Exception {
        due(now.plusSeconds(60), ft);
        JsonNode past = page(api.cd(), "?ftUserId=" + ft.id() + "&page=50&size=100");
        assertThat(past.path("items").size()).isZero();
        assertThat(past.path("total").asLong()).isEqualTo(oracle("ft_user_id = " + ft.id())).isPositive();
        JsonNode none = page(api.cd(), "?woCode=KHONG-CO");
        assertThat(none.path("items").size()).isZero();
        assertThat(none.path("total").asLong()).isZero();
    }

    /** All pages together hold every work order once, in the order Oracle gives for the documented rule. */
    @Test
    void q23_bothSortOrdersHoldAcrossAllPages() throws Exception {
        clock.set(creation);
        for (int i = 0; i < 2; i++) { // equal priority, due and creation time: only the ID is left to decide
            due(now.plusSeconds(60), ft);
            api.alarm("GNOC", "Q23-" + i + "-" + api.run, "A1", "WARNING").ok(201);
        }
        assertThat(ids("")).isEqualTo(oracleIds("priority, due_at NULLS LAST, id"));
        assertThat(ids("?sort=priority,asc")).isEqualTo(oracleIds("priority, due_at NULLS LAST, id"));
        assertThat(ids("?sort=createdAt,desc")).isEqualTo(oracleIds("created_at DESC, id DESC"));
        assertThat(api.count("SELECT COUNT(*) FROM work_orders WHERE due_at IS NULL")).as("rows without a due date").isGreaterThan(1);
    }

    // ---------------------------------------------------------------- helpers

    private static final List<String> STATES = List.of("WAITING_CD", "WAITING_FT", "IN_PROGRESS", "PAUSED", "PENDING_APPROVAL", "CLOSED",
            "REJECTED_BY_CD");

    /** Seven work orders: the one waiting for CD is a P3 alarm without a due date, the others are manual P2 and not overdue. */
    private void makeOneInEachState() throws Exception {
        clock.set(creation);
        Instant later = now.plusSeconds(3600);
        api.alarm("GNOC", "Q23-" + UUID.randomUUID(), "A1", "MINOR").ok(201);
        due(later, ft);
        api.command(ft, due(later, ft), "accept", 2, "").ok(200);
        paused(due(later, ft));
        long submitted = due(later, ft);
        api.command(ft, submitted, "accept", 2, "").ok(200);
        api.command(ft, submitted, "complete", 3, "\"description\":\"Xong\"").ok(200);
        closed(due(later, ft));
        rejected(due(later, null));
    }

    private long due(Instant at, Actor worker) throws Exception {
        Instant reading = clock.instant();
        clock.set(creation);
        long id = api.create(UUID.randomUUID().toString(), "Q34 " + api.run, "\"dueAt\":\"" + at + "\""
                + (worker == null ? "" : ",\"ftUserId\":" + worker.id())).ok(201).path("ticketId").asLong();
        clock.set(reading);
        return id;
    }

    private long paused(long id) throws Exception {
        api.command(ft, id, "accept", 2, "").ok(200);
        api.command(ft, id, "pause", 3, "\"reason\":\"Chờ điện\"").ok(200);
        return id;
    }

    private long closed(long id) throws Exception {
        api.command(ft, id, "accept", 2, "").ok(200);
        api.command(ft, id, "complete", 3, "\"description\":\"Xong\"").ok(200);
        api.command(api.cd(), id, "approve", 4, "\"decision\":\"ok\"").ok(200);
        return id;
    }

    private long rejected(long id) throws Exception {
        api.command(api.cd(), id, "reject", 1, "\"reason\":\"Trùng việc\"").ok(200);
        return id;
    }

    private JsonNode summary() throws Exception {
        return api.send("GET", "/dashboard/summary", api.cd(), null).ok(200);
    }

    private static long moved(JsonNode before, JsonNode after, String group, String key) {
        return after.path(group).path(key).asLong() - before.path(group).path(key).asLong();
    }

    private JsonNode page(Actor who, String query) throws Exception {
        return api.send("GET", "/tickets" + query, who, null).ok(200);
    }

    private long total(Actor who, String query) throws Exception {
        return page(who, query + (query.isEmpty() ? "?" : "&") + "size=1").path("total").asLong();
    }

    private List<Long> ids(String query) throws Exception {
        List<Long> all = new ArrayList<>();
        for (int n = 0; ; n++) {
            JsonNode page = page(api.cd(), query + (query.isEmpty() ? "?" : "&") + "size=100&page=" + n);
            page.path("items").forEach(i -> all.add(i.path("ticketId").asLong()));
            if (page.path("items").size() < 100) {
                assertThat(page.path("total").asLong()).isEqualTo(all.size());
                return all;
            }
        }
    }

    private long oracle(String condition) {
        return api.count("SELECT COUNT(*) FROM work_orders WHERE " + condition);
    }

    private List<Long> oracleIds(String order) {
        return api.jdbc.queryForList("SELECT id FROM work_orders ORDER BY " + order, Long.class);
    }
}
