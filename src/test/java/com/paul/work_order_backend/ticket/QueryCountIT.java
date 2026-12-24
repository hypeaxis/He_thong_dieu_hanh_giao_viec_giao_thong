package com.paul.work_order_backend.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.AppInstance;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import tools.jackson.databind.JsonNode;

/** AUD-16 (B06.4, docs/wo-be/07-TRANSACTIONS.md section 4): a page of 20 rows takes as many SQL statements as a page of 1. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class QueryCountIT {

    private AppInstance app;
    private WoApi api;
    private Statistics statistics;
    private final Actor[] fts = new Actor[4];

    /** 20 work orders of four FTs; every one was reworked once, so each row needs an FT name and a rework reason. */
    @BeforeAll
    void createWork() throws Exception {
        app = AppInstance.start(Map.of("spring.jpa.properties.hibernate.generate_statistics", true,
                "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener", "off"));
        api = app.api();
        statistics = app.bean(EntityManagerFactory.class).unwrap(SessionFactory.class).getStatistics();
        for (int i = 0; i < 4; i++) {
            fts[i] = api.newFt("n" + i);
        }
        for (int i = 0; i < 20; i++) {
            Actor next = fts[i % 4];
            api.command(api.cd(), api.submittedTicket(fts[0]), "approve", 4,
                    "\"decision\":\"not_ok\",\"reason\":\"Lý do " + i + "\",\"ftUserId\":" + next.id()).ok(200);
        }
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
    void aud16_t02TakesTheSameNumberOfStatementsForOneRowAndForTwenty() throws Exception {
        String uri = "/tickets?sort=createdAt,desc&status=WAITING_FT&size=";
        JsonNode page = api.send("GET", uri + 20, api.cd(), null).ok(200);
        assertThat(page.path("items").valueStream().map(n -> n.path("lastReworkReason").asString()).distinct().count()).isEqualTo(20);
        assertThat(page.path("items").valueStream().map(n -> n.path("ftName").asString()).distinct().count()).isEqualTo(4);
        sameCount("T02", uri + 1, uri + 20);
    }

    @Test
    void aud16_a09TakesTheSameNumberOfStatementsForOneRowAndForTwenty() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        String uri = "/users/" + fts[0].id() + "/history?from=" + today.minusDays(1) + "&to=" + today + "&size=";
        sameCount("A09", uri + 1, uri + 20);
    }

    private void sameCount(String name, String oneRow, String twentyRows) throws Exception {
        long one = statements(oneRow, 1);
        long twenty = statements(twentyRows, 20);
        System.out.println("SQL_COUNT " + name + " rows=1 statements=" + one + " rows=20 statements=" + twenty);
        assertThat(one).as("the counter works").isGreaterThan(2);
        assertThat(twenty).as(name + " statements for 20 rows").isEqualTo(one);
    }

    private long statements(String uri, int rows) throws Exception {
        long before = statistics.getPrepareStatementCount();
        assertThat(api.send("GET", uri, api.cd(), null).ok(200).path("items").size()).isEqualTo(rows);
        return statistics.getPrepareStatementCount() - before;
    }
}
