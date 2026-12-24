package com.paul.work_order_backend.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.integration.push.PushDeliveryRecord;
import com.paul.work_order_backend.support.BaseIntegrationIT;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Reply;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.Map;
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

/** Q05: who owns a shared phone (docs/wo-be/12-TEST-PLAN.md). Number 13 after a restart is in RestartIT. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DeviceBindingIT extends BaseIntegrationIT {

    private WoApi api;
    private Actor ftA;
    private Actor ftB;

    @BeforeAll
    void createPeople(@Autowired ApplicationContext app) throws Exception {
        api = new WoApi(port, app);
        ftA = api.newFt("a");
        ftB = api.newFt("b");
    }

    @AfterAll
    void removePeople() {
        api.close();
    }

    @Test
    void q05_twelveBefore11KeepsBAndTheLateRequestCannotTakeAnotherPhonesToken() throws Exception {
        String x = api.device("x");
        String y = api.device("y");
        String tokenY = "tok-" + y;
        JsonNode reg10 = api.register(ftA, x, "tok-" + x, 10).ok(200);
        api.register(ftB, x, "tok-" + x, 12).ok(200);
        api.register(ftA, y, tokenY, 1).ok(200);
        String rowX = row(x);
        String rowY = row(y);
        assertThat(rowX).startsWith(ftB.id() + "|12|1|tok-" + x);
        assertThat(rowY).startsWith(ftA.id() + "|1|1|" + tokenY);

        api.register(ftA, x, "tok-" + x, 11).fails(409, "STALE_DEVICE_REGISTRATION");
        api.register(ftA, x, tokenY, 11).fails(409, "STALE_DEVICE_REGISTRATION");
        api.register(ftB, x, tokenY, 12).fails(409, "STALE_DEVICE_REGISTRATION");
        assertThat(row(x)).as("phone of B").isEqualTo(rowX);
        assertThat(row(y)).as("phone whose token the late request carried").isEqualTo(rowY);

        logout(ftA, x, reg10);
        assertThat(row(x)).as("phone of B after the old logout").isEqualTo(rowX);
    }

    @Test
    void q05_elevenBefore12EndsWithB() throws Exception {
        String x = api.device("x2");
        api.register(ftA, x, "tok-" + x, 10).ok(200);
        JsonNode reg11 = api.register(ftA, x, "tok-" + x, 11).ok(200);
        api.register(ftB, x, "tok-" + x, 12).ok(200);
        String owned = row(x);
        assertThat(owned).startsWith(ftB.id() + "|12|1|");
        api.register(ftA, x, "tok-" + x, 11).fails(409, "STALE_DEVICE_REGISTRATION");
        logout(ftA, x, reg11);
        assertThat(row(x)).isEqualTo(owned);
    }

    /** Both numbers at once on two connections: whichever Oracle serves first, B ends up as the owner. */
    @Test
    void q05_elevenAnd12AtTheSameTimeEndWithB() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 10; round++) {
                String x = api.device("race" + round);
                api.register(ftA, x, "tok-" + x, 10).ok(200);
                CyclicBarrier start = new CyclicBarrier(2);
                Future<Reply> eleven = pool.submit(() -> registerAt(start, ftA, x, 11));
                Future<Reply> twelve = pool.submit(() -> registerAt(start, ftB, x, 12));
                twelve.get(15, TimeUnit.SECONDS).ok(200);
                Reply late = eleven.get(15, TimeUnit.SECONDS);
                if (late.status() != 200) {
                    late.fails(409, "STALE_DEVICE_REGISTRATION");
                }
                assertThat(row(x)).as("round " + round).startsWith(ftB.id() + "|12|1|tok-" + x);
            }
        }
    }

    @Test
    void q05_afterRemovingOneOfTwoPhonesNewWorkGoesOnlyToTheOther() throws Exception {
        Actor ft = api.newFt("two");
        long kept = api.register(ft, api.device("kept"), "tok-" + api.device("kept"), 1).ok(200).path("id").asLong();
        long removed = api.register(ft, api.device("gone"), "tok-" + api.device("gone"), 1).ok(200).path("id").asLong();
        assertThat(api.deliveries(api.newTicket(ft))).extracting(PushDeliveryRecord::deviceRowId).containsExactlyInAnyOrder(kept, removed);
        assertThat(api.send("DELETE", "/devices/" + removed, api.admin(), null).status()).isEqualTo(204);
        assertThat(api.deliveries(api.newTicket(ft))).extracting(PushDeliveryRecord::deviceRowId).containsExactly(kept);
    }

    /** Another connection holds the row of the phone longer than the 5 seconds A02 waits (07-TRANSACTIONS.md). */
    @Test
    void a02_logoutOfALockedPhoneIs503AndCanBeRepeated() throws Exception {
        String x = api.device("busy");
        JsonNode registration = api.register(ftA, x, "tok-" + x, 1).ok(200);
        String bound = row(x);
        String body = WoApi.json(Map.of("deviceId", x, "bindingId", registration.path("bindingId").asString()));

        try (Connection other = api.jdbc.getDataSource().getConnection()) {
            other.setAutoCommit(false);
            try (PreparedStatement lock = other.prepareStatement("SELECT id FROM user_devices WHERE device_id = ? FOR UPDATE")) {
                lock.setString(1, x);
                assertThat(lock.executeQuery().next()).isTrue();
                api.send("POST", "/auth/logout", ftA, body).fails(503, "WRITE_BUSY");
            } finally {
                other.rollback();
                other.setAutoCommit(true);
            }
        }
        assertThat(row(x)).as("phone after the refused logout").isEqualTo(bound);

        assertThat(api.send("POST", "/auth/logout", ftA, body).status()).isEqualTo(204);
        assertThat(row(x)).as("phone after the repeated logout").startsWith(ftA.id() + "|1|0||");
    }

    private Reply registerAt(CyclicBarrier start, Actor ft, String deviceId, long seq) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        return api.register(ft, deviceId, "tok-" + deviceId, seq);
    }

    private void logout(Actor ft, String deviceId, JsonNode registration) throws Exception {
        assertThat(api.send("POST", "/auth/logout", ft, WoApi.json(Map.of("deviceId", deviceId, "bindingId",
                registration.path("bindingId").asString()))).status()).isEqualTo(204);
    }

    private String row(String deviceId) {
        return api.jdbc.queryForObject("SELECT user_id || '|' || registration_seq || '|' || is_active || '|' || push_token || '|'"
                + " || binding_id FROM user_devices WHERE device_id = ?", String.class, deviceId);
    }
}
