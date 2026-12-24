package com.paul.work_order_backend.push;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.integration.push.PushGateway;
import com.paul.work_order_backend.integration.push.RecordingPushGateway;
import com.paul.work_order_backend.integration.push.PushDeliveryRecord;
import com.paul.work_order_backend.integration.push.PushMessage;
import com.paul.work_order_backend.integration.push.PushOutcome;
import com.paul.work_order_backend.support.AppInstance;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Reply;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;

/** Q24 and Q26 (docs/wo-be/06-AUTH-DEVICES-PUSH.md section 4) with a provider played by the test: one worker, one waiting place. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@ExtendWith(OutputCaptureExtension.class)
class PushDeliveryIT {

    private interface Provider {
        PushOutcome answer(PushMessage message) throws Exception;
    }

    /** MOCK until a test gives it a provider; then it behaves like FCM. Records every message handed to it. */
    private static final class FakeGateway extends RecordingPushGateway {
        private volatile Provider provider;

        FakeGateway() {
            super(Clock.systemUTC());
        }

        @Override
        public String mode() {
            return provider == null ? "MOCK" : "FCM";
        }

        @Override
        public PushSendResult send(PushMessage message) {
            PushSendResult recorded = super.send(message);
            if (provider == null) {
                return recorded;
            }
            try {
                PushOutcome outcome = provider.answer(message);
                return new PushSendResult(outcome, outcome == PushOutcome.PROVIDER_ACCEPTED ? null : outcome.name());
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    private final FakeGateway gateway = new FakeGateway();
    private AppInstance app;
    private WoApi api;

    @BeforeAll
    void start() throws Exception {
        app = AppInstance.start(Map.of("app.push.worker-threads", 1, "app.push.queue-capacity", 1), new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                return bean instanceof PushGateway ? gateway : bean;
            }
        });
        api = app.api();
        api.admin();
        api.cd();
    }

    @AfterEach
    void backToMock() {
        gateway.provider = null;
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
    void q24_testPushReachesExactlyTheChosenPhoneAndNoneAfterRemoval() throws Exception {
        Actor ft = api.newFt("two");
        long one = phone(ft, "one", "tok-one-" + api.run, 1);
        long two = phone(ft, "two", "tok-two-" + api.run, 1);
        long events = api.count("SELECT COUNT(*) FROM wo_events");
        for (Map.Entry<Long, String> target : List.of(Map.entry(one, "one"), Map.entry(two, "two"), Map.entry(one, "one"))) {
            int before = api.deliveriesTo(ft).size();
            JsonNode answer = testPush(target.getKey()).ok(202);
            assertThat(answer.path("mode").asString() + " " + answer.path("result").asString()).isEqualTo("MOCK RECORDED");
            assertThat(answer.path("deviceId").asString()).isEqualTo(api.device(target.getValue()));
            List<PushDeliveryRecord> sent = api.deliveriesTo(ft);
            assertThat(sent).hasSize(before + 1);
            assertThat(sent.getLast().deviceRowId()).isEqualTo(target.getKey());
            assertThat(sent.getLast().type() + " " + sent.getLast().ticketId()).isEqualTo("TEST null");
        }
        assertThat(api.send("DELETE", "/devices/" + one, api.admin(), null).status()).isEqualTo(204);
        testPush(one).fails(409, "DEVICE_UNAVAILABLE");
        testPush(two).ok(202);
        assertThat(api.deliveriesTo(ft)).extracting(PushDeliveryRecord::deviceRowId).containsExactly(one, two, one, two);
        assertThat(api.count("SELECT COUNT(*) FROM wo_events")).as("A08 writes no work order event").isEqualTo(events);
    }

    @Test
    void q26_unregisteredRemovesOnlyTheTokenThatFailed() throws Exception {
        for (boolean byWorkOrder : List.of(true, false)) {
            Actor ft = api.newFt("dead" + byWorkOrder);
            String deadToken = "tok-dead-" + byWorkOrder + api.run;
            long dead = phone(ft, "dead" + byWorkOrder, deadToken, 1);
            long alive = phone(ft, "alive" + byWorkOrder, "tok-alive-" + byWorkOrder + api.run, 1);
            gateway.provider = m -> m.pushToken().equals(deadToken) ? PushOutcome.UNREGISTERED : PushOutcome.PROVIDER_ACCEPTED;
            if (byWorkOrder) {
                assertThat(api.pushes(api.newTicket(ft))).as("both phones were tried").hasSize(2);
            } else {
                assertThat(testPush(dead).ok(202).path("result").asString()).isEqualTo("QUEUED");
                assertThat(api.deliveriesTo(ft)).hasSize(1);
            }
            assertThat(row(dead)).isEqualTo(ft.id() + "|0||1");
            assertThat(row(alive)).startsWith(ft.id() + "|1|tok-alive-");
            testPush(dead).fails(409, "DEVICE_UNAVAILABLE");
        }
    }

    /** The provider's answer about the old token arrives after the phone was registered again. */
    @Test
    void q26_unregisteredForAnOldBindingKeepsTheNewToken() throws Exception {
        Actor other = api.newFt("other");
        for (String change : List.of("new token", "same token, new binding", "other owner")) {
            String name = "re" + change.length();
            Actor ft = api.newFt(name);
            String token = "tok-" + name + api.run;
            long id = phone(ft, name, token, 1);
            Actor owner = change.equals("other owner") ? other : ft;
            String newToken = change.startsWith("same") ? token : token + "-2";
            gateway.provider = m -> {
                api.register(owner, api.device(name), newToken, 2).ok(200);
                return PushOutcome.UNREGISTERED;
            };
            assertThat(api.pushes(api.newTicket(ft))).containsExactly("ASSIGNED:" + ft.id());
            assertThat(row(id)).as(change).isEqualTo(owner.id() + "|1|" + newToken + "|2");
        }
    }

    @Test
    void q26_fullQueueIs503ForTestPushAndNeverUndoesAnAssignment(CapturedOutput output) throws Exception {
        Actor ft = api.newFt("queue");
        long id = phone(ft, "queue", "tok-queue-" + api.run, 1);
        long before = api.newTicket(null);
        api.deliveriesTo(ft); // the queue is empty now
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        gateway.provider = m -> {
            sending.countDown();
            assertThat(release.await(30, TimeUnit.SECONDS)).isTrue();
            return PushOutcome.PROVIDER_ACCEPTED;
        };
        long created;
        try {
            testPush(id).ok(202);
            assertThat(sending.await(5, TimeUnit.SECONDS)).as("the worker is busy").isTrue();
            testPush(id).ok(202);
            testPush(id).fails(503, "PUSH_UNAVAILABLE");

            JsonNode wo = api.create(UUID.randomUUID().toString(), "Q26", "\"dueAt\":\"" + WoApi.inHours(5) + "\",\"ftUserId\":" + ft.id())
                    .ok(201);
            created = wo.path("ticketId").asLong();
            assertThat(wo.path("status").asString()).isEqualTo("WAITING_FT");
            assertThat(api.command(api.cd(), before, "assign", 1, "\"ftUserId\":" + ft.id()).ok(200).path("version").asLong()).isEqualTo(2);
        } finally {
            release.countDown();
        }
        assertThat(api.deliveriesTo(ft)).as("only the two accepted test pushes").extracting(r -> r.type().name()).containsExactly("TEST", "TEST");
        for (long ticket : List.of(created, before)) {
            assertThat(api.count("SELECT version FROM work_orders WHERE id = ? AND status = 'WAITING_FT'", ticket)).isEqualTo(2);
            assertThat(api.actions(ticket)).containsExactly("CREATED", "ASSIGNED");
            assertThat(output.getAll().lines().filter(l -> l.contains("PUSH_DELIVERY") && l.contains("ticketId=" + ticket + " ")).toList())
                    .hasSize(1).first().asString().contains("outcome=FAILED", "errorCode=QUEUE_FULL", "userId=" + ft.id());
        }
        assertThat(row(id)).as("the phone is still registered").startsWith(ft.id() + "|1|tok-queue-");
    }

    private long phone(Actor ft, String name, String token, long seq) throws Exception {
        return api.register(ft, api.device(name), token, seq).ok(200).path("id").asLong();
    }

    private Reply testPush(long rowId) throws Exception {
        return api.send("POST", "/devices/" + rowId + "/test-push", api.admin(), "{}");
    }

    /** "userId|isActive|pushToken|registrationSeq". */
    private String row(long id) {
        return api.jdbc.queryForObject("SELECT user_id || '|' || is_active || '|' || push_token || '|' || registration_seq FROM user_devices"
                + " WHERE id = ?", String.class, id);
    }
}
