package com.paul.work_order_backend.alarm;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.AppInstance;
import com.paul.work_order_backend.support.RaceGate;
import com.paul.work_order_backend.support.TcpProxy;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Reply;
import com.paul.work_order_backend.service.ticket.CreationKeyHasher;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.JsonNode;

/** Q15, Q16 and the race of Q18 (docs/wo-be/09-ALARMS-SCHEDULES.md section 1). Q17 is in RestartIT. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AlarmSourceIT {

    private static final int ROUNDS = 10;

    private final RaceGate gate = new RaceGate();
    private TcpProxy redis;
    private AppInstance app;
    private WoApi api;
    private Actor ft;

    @BeforeAll
    void start() throws Exception {
        redis = new TcpProxy(6379);
        // Only shortens how long each call waits for the missing Redis
        app = AppInstance.start(Map.of("spring.data.redis.port", redis.port(), "spring.data.redis.timeout", "300ms"), gate.asBean());
        api = app.api();
        api.cd();
        ft = api.newFtWithDevice("a");
    }

    @AfterAll
    void stop() throws Exception {
        if (api != null) {
            api.close();
        }
        if (app != null) {
            app.close();
        }
        redis.close();
    }

    @Test
    void q15_closingOneTicketLeavesTheOthersOfTheSameStationWaiting() throws Exception {
        String t1 = "Q15-1-" + api.run;
        long gnoc1 = id(api.alarm("GNOC", t1, "A1", "MAJOR").ok(201));
        long gnoc2 = id(api.alarm("GNOC", "Q15-2-" + api.run, "A1", "MAJOR").ok(201));
        long nocpro1 = id(api.alarm("NOCPRO", t1, "A1", "MAJOR").ok(201));
        String second = api.state(gnoc2);
        String third = api.state(nocpro1);
        assertThat(second).startsWith("1|WAITING_CD|");
        assertThat(third).startsWith("1|WAITING_CD|");
        api.command(api.cd(), gnoc1, "assign", 1, "\"ftUserId\":" + ft.id() + ",\"dueAt\":\"" + WoApi.inHours(5) + "\"").ok(200);
        api.command(ft, gnoc1, "accept", 2, "").ok(200);
        api.command(ft, gnoc1, "complete", 3, "\"description\":\"Xong\"").ok(200);
        assertThat(api.command(api.cd(), gnoc1, "approve", 4, "\"decision\":\"ok\"").ok(200).path("status").asString()).isEqualTo("CLOSED");
        assertThat(api.state(gnoc2)).isEqualTo(second);
        assertThat(api.state(nocpro1)).isEqualTo(third);
    }

    @Test
    void q16_replayAfterTheRedisLockExpired() throws Exception {
        awaitRedis();
        String ticket = "Q16-ttl-" + api.run;
        long id = id(api.alarm("GNOC", ticket, "A1", "MAJOR").ok(201));
        String lock = "wo:ingest:" + app.bean(CreationKeyHasher.class).sha256Hex("[\"GNOC\",\"" + ticket + "\"]");
        StringRedisTemplate template = app.bean(StringRedisTemplate.class);
        assertThat(template.hasKey(lock)).as("lock taken by the first N01").isTrue();
        long deadline = System.nanoTime() + 7_000_000_000L;
        while (template.hasKey(lock)) {
            assertThat(System.nanoTime()).as("lock lives longer than 5 s").isLessThan(deadline);
            Thread.sleep(100);
        }
        String before = api.state(id);
        assertThat(id(api.alarm("GNOC", ticket, "A1", "MAJOR").ok(200))).isEqualTo(id);
        assertThat(api.state(id)).isEqualTo(before);
        assertOneOfEach(id, ticket);
    }

    @Test
    void q16_twoSameAlarmsAtOnceMakeOneWorkOrder() throws Exception {
        awaitRedis();
        for (int round = 0; round < ROUNDS; round++) {
            sameAlarmTwice("Q16-" + round + "-" + api.run);
        }
    }

    @Test
    void q16_withoutRedisOracleAloneStopsDuplicates() throws Exception {
        String known = "Q16-known-" + api.run;
        long id = id(api.alarm("GNOC", known, "A1", "MAJOR").ok(201));
        redis.down();
        try {
            String before = api.state(id);
            assertThat(id(api.alarm("GNOC", known, "A1", "MAJOR").ok(200))).isEqualTo(id);
            assertThat(api.state(id)).isEqualTo(before);
            assertOneOfEach(id, known);
            for (int round = 0; round < ROUNDS; round++) {
                sameAlarmTwice("Q16-down-" + round + "-" + api.run);
            }
        } finally {
            redis.up();
        }
    }

    private void sameAlarmTwice(String ticket) throws Exception {
        List<Reply> r = gate.run(List.of(() -> api.alarm("GNOC", ticket, "A1", "MAJOR", RaceGate.HEADER, RaceGate.MEET),
                () -> api.alarm("GNOC", ticket, "A1", "MAJOR", RaceGate.HEADER, RaceGate.MEET)));
        assertThat(r).extracting(Reply::status).as(ticket).containsExactlyInAnyOrder(201, 200);
        assertThat(id(r.get(0).json())).isEqualTo(id(r.get(1).json()));
        assertOneOfEach(id(r.get(0).json()), ticket);
    }

    private void assertOneOfEach(long id, String ticket) {
        assertThat(api.count("SELECT COUNT(*) FROM work_orders WHERE external_ticket_id = ?", ticket)).as("work orders").isEqualTo(1);
        assertThat(api.count("SELECT COUNT(*) FROM alarms WHERE ticket_id = ?", id)).as("alarms").isEqualTo(1);
        assertThat(api.count("SELECT version FROM work_orders WHERE id = ?", id)).as("version").isEqualTo(1);
        assertThat(api.actions(id)).containsExactly("CREATED");
    }

    /** Both N01 have looked for the ticket and found nothing; the loser must still add its own alarm. */
    @Test
    void q18_twoDifferentAlarmsAtOnceOnANewTicketKeepBothAndTheWorstSeverity() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            String ticket = "Q18-" + round + "-" + api.run;
            List<Reply> r = gate.run(List.of(() -> api.alarm("GNOC", ticket, "A1", "WARNING", RaceGate.HEADER, RaceGate.MEET),
                    () -> api.alarm("GNOC", ticket, "A2", "CRITICAL", RaceGate.HEADER, RaceGate.MEET)));
            assertThat(r).extracting(Reply::status).as(ticket).containsExactlyInAnyOrder(201, 200);
            long id = id(r.get(0).json());
            assertThat(id(r.get(1).json())).isEqualTo(id);
            JsonNode wo = api.detail(api.cd(), id).ok(200);
            assertThat(wo.path("priority").asString()).isEqualTo("P1");
            assertThat(wo.path("version").asLong()).isEqualTo(2);
            assertThat(wo.path("status").asString()).isEqualTo("WAITING_CD");
            assertThat(wo.path("alarms").valueStream().map(a -> a.path("externalAlarmId").asString() + a.path("severity").asString()).toList())
                    .containsExactlyInAnyOrder("A1WARNING", "A2CRITICAL");
            assertThat(api.actions(id)).containsExactly("CREATED");
            assertThat(api.count("SELECT COUNT(*) FROM work_orders WHERE external_ticket_id = ?", ticket)).isEqualTo(1);
        }
    }

    /** After an outage the Redis client reconnects by itself, with growing pauses. */
    private void awaitRedis() throws Exception {
        StringRedisTemplate template = app.bean(StringRedisTemplate.class);
        long deadline = System.nanoTime() + 40_000_000_000L;
        while (true) {
            try {
                template.hasKey("wo:it:ping");
                return;
            } catch (RuntimeException ex) {
                assertThat(System.nanoTime()).as("Redis client did not reconnect in 40 s").isLessThan(deadline);
                Thread.sleep(100);
            }
        }
    }

    private static long id(JsonNode wo) {
        return wo.path("ticketId").asLong();
    }
}
