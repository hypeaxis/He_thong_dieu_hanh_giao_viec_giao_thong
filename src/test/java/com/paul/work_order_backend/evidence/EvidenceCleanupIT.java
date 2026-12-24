package com.paul.work_order_backend.evidence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verifyNoInteractions;

import com.paul.work_order_backend.integration.storage.ObjectStore;
import com.paul.work_order_backend.integration.storage.UploadGrantStore;
import com.paul.work_order_backend.support.BaseIntegrationIT;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.TransactionSystemException;
import tools.jackson.databind.JsonNode;

/** T10 image cleanup when the submit fails (docs/wo-be/08-EVIDENCE-MINIO.md section 3, F01: BE-007). Real Oracle, Redis and MinIO. */
@ExtendWith(OutputCaptureExtension.class)
class EvidenceCleanupIT extends BaseIntegrationIT {

    enum Fault {
        NONE,
        /** The database rolled back and the connection broke. */
        COMMIT_LOST,
        /** The database committed, but the answer never arrived. */
        COMMIT_DONE_ANSWER_LOST,
        /** As above, and the database stays unreachable afterwards. */
        COMMIT_DONE_THEN_DATABASE_DOWN
    }

    private static final AtomicReference<Fault> FAULT = new AtomicReference<>(Fault.NONE);
    private static final AtomicReference<Boolean> DATABASE_DOWN = new AtomicReference<>(false);
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @TestConfiguration
    static class FaultyTransactions {
        @Bean
        static BeanPostProcessor faultyTransactionManager() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    return bean instanceof PlatformTransactionManager real ? new FaultyManager(real) : bean;
                }
            };
        }
    }

    /** Breaks only the REQUIRES_NEW transactions, which T10 uses for its write. */
    private record FaultyManager(PlatformTransactionManager real) implements PlatformTransactionManager {
        private static final ThreadLocal<TransactionStatus> WRITE = new ThreadLocal<>();

        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            boolean requiresNew = definition != null
                    && definition.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW;
            if (requiresNew && DATABASE_DOWN.get()) {
                throw new CannotCreateTransactionException("test: database down");
            }
            TransactionStatus status = real.getTransaction(definition);
            if (requiresNew) {
                WRITE.set(status);
            }
            return status;
        }

        @Override
        public void commit(TransactionStatus status) {
            Fault fault = status == WRITE.get() ? FAULT.getAndSet(Fault.NONE) : Fault.NONE;
            if (fault == Fault.COMMIT_LOST) {
                real.rollback(status);
            } else {
                real.commit(status);
            }
            if (fault != Fault.NONE) {
                DATABASE_DOWN.set(fault == Fault.COMMIT_DONE_THEN_DATABASE_DOWN);
                throw new TransactionSystemException("test: connection lost during commit");
            }
        }

        @Override
        public void rollback(TransactionStatus status) {
            real.rollback(status);
        }
    }

    private record Reply(int status, JsonNode json) {
    }

    /** A work order at version 3, IN_PROGRESS, with images already uploaded. */
    private record Ready(long id, List<String> tmpKeys) {
    }

    @Autowired
    private JdbcTemplate jdbc;
    @MockitoSpyBean
    private ObjectStore objectStore;
    @MockitoSpyBean
    private UploadGrantStore grantStore;

    private MinioClient minio;
    private byte[] image;
    private String jwtCd;
    private String jwtFt;
    private long ftId;

    @BeforeEach
    void setUp() throws Exception {
        minio = MinioClient.builder().endpoint("http://127.0.0.1:9000")
                .credentials(envOrFail("MINIO_IT_ACCESS_KEY"), envOrFail("MINIO_IT_SECRET_KEY")).build();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "jpg", out);
        image = out.toByteArray();
        jwtCd = login("cd.demo", "SEED_CD_PASSWORD").path("accessToken").asString();
        JsonNode ft = login("ft.a", "SEED_FTA_PASSWORD");
        jwtFt = ft.path("accessToken").asString();
        ftId = ft.path("user").path("id").asLong();
    }

    @AfterEach
    void clearFaults() {
        FAULT.set(Fault.NONE);
        DATABASE_DOWN.set(false);
    }

    @Test
    void errorInsideTheTransactionRemovesTheFinalImages() throws Exception {
        Ready wo = ready(2);
        // Occupies the event version T10 is about to write, so Oracle rejects the insert (UK_EVT_VER)
        jdbc.update("INSERT INTO wo_events (id, ticket_id, actor_id, actor_type, action, from_status, to_status, reason,"
                + " created_at, assignment_no, ft_user_id, wo_version) SELECT seq_wo_events.NEXTVAL, ticket_id, actor_id, actor_type,"
                + " action, from_status, to_status, reason, created_at, assignment_no, ft_user_id, 4 FROM wo_events"
                + " WHERE ticket_id = ? AND wo_version = 3", wo.id());
        try {
            assertThat(submit(wo).status()).isEqualTo(500);
            assertNothingSubmitted(wo);
        } finally {
            jdbc.update("DELETE FROM wo_events WHERE ticket_id = ? AND wo_version = 4", wo.id());
        }
        assertThat(submit(wo).status()).as("tmp images and grants are still usable").isEqualTo(200);
    }

    @Test
    void lostCommitThatRolledBackRemovesTheFinalImages() throws Exception {
        Ready wo = ready(2);
        FAULT.set(Fault.COMMIT_LOST);
        assertThat(submit(wo).status()).isEqualTo(500);
        assertThat(FAULT.get()).as("fault was used").isEqualTo(Fault.NONE);
        assertNothingSubmitted(wo);
    }

    @Test
    void committedSubmitKeepsItsImagesWhenTheAnswerIsLost() throws Exception {
        Ready wo = ready(2);
        FAULT.set(Fault.COMMIT_DONE_ANSWER_LOST);
        Reply r = submit(wo);
        assertThat(r.status()).isEqualTo(500);
        assertThat(r.json().path("code").asString()).isEqualTo("INTERNAL_ERROR");
        assertSubmittedAndReadable(wo, 2);
    }

    @Test
    void imagesAreKeptWhenTheCheckFailsToo(CapturedOutput output) throws Exception {
        Ready wo = ready(1);
        FAULT.set(Fault.COMMIT_DONE_THEN_DATABASE_DOWN);
        Reply r = submit(wo);
        assertThat(r.status()).isEqualTo(500);
        assertThat(DATABASE_DOWN.get()).as("fault was used").isTrue();
        DATABASE_DOWN.set(false);
        assertSubmittedAndReadable(wo, 1);

        String warning = output.getAll().lines().filter(l -> l.contains("WARN") && l.contains("ticketId=" + wo.id()))
                .findFirst().orElse("");
        assertThat(warning).contains(r.json().path("traceId").asString()).doesNotContain("final/").doesNotContain("tmp/");
    }

    @Test
    void loserOfTwoSubmitsRemovesOnlyItsOwnImages() throws Exception {
        for (int round = 0; round < 5; round++) {
            Ready wo = ready(2);
            CyclicBarrier bothValidated = new CyclicBarrier(2);
            // Both requests hold their images before either opens the write transaction
            doAnswer(call -> {
                Object size = call.callRealMethod();
                if (call.<String>getArgument(0).endsWith(uuidOf(wo.tmpKeys().get(1)))) {
                    bothValidated.await(10, TimeUnit.SECONDS);
                }
                return size;
            }).when(objectStore).statSize(anyString());
            assertThat(submitTwice(wo)).containsExactlyInAnyOrder("200 ", "409 VERSION_CONFLICT");
            assertSubmittedAndReadable(wo, 2);
        }
    }

    /** The winner may already have removed the tmp images: the loser must still see 409, not INVALID_IMAGE. */
    @Test
    void loserSeesConflictWhenTheWinnerAlreadyRemovedTheTmpImage() throws Exception {
        Ready wo = ready(1);
        AtomicReference<Boolean> first = new AtomicReference<>(true);
        doAnswer(call -> {
            if (first.getAndSet(false)) {
                assertThat(submit(wo).status()).as("competing submit").isEqualTo(200);
            }
            return call.callRealMethod();
        }).when(objectStore).readBounded(anyString(), anyInt());
        Reply loser = submit(wo);
        assertThat(loser.status()).isEqualTo(409);
        assertThat(loser.json().path("code").asString()).isEqualTo("VERSION_CONFLICT");
        assertThat(loser.json().path("currentVersion").asLong()).isEqualTo(4);
        assertSubmittedAndReadable(wo, 1);
    }

    @Test
    void textOnlySubmitAndRejectedCommandsNeverTouchRedisOrMinio() throws Exception {
        Ready wo = ready(1);
        clearInvocations(objectStore, grantStore);
        String key = wo.tmpKeys().getFirst();
        assertThat(complete(wo.id(), "{\"expectedVersion\":2,\"imageKeys\":[\"" + key + "\"]}").status()).isEqualTo(409);
        assertThat(complete(wo.id(), "{\"expectedVersion\":3}").status()).isEqualTo(422);
        assertThat(send("POST", "/tickets/" + wo.id() + "/evidence-upload-urls", jwtFt,
                "{\"expectedVersion\":3,\"files\":[]}").status()).isEqualTo(422);
        assertThat(complete(wo.id(), "{\"expectedVersion\":3,\"description\":\"Chỉ chữ\"}").status()).isEqualTo(200);
        verifyNoInteractions(objectStore, grantStore);
    }

    // ---------------------------------------------------------------- helpers

    private void assertNothingSubmitted(Ready wo) throws Exception {
        assertThat(count("SELECT COUNT(*) FROM wo_evidences WHERE ticket_id = ?", wo.id())).as("evidence rows").isZero();
        assertThat(count("SELECT version FROM work_orders WHERE id = ?", wo.id())).as("version").isEqualTo(3);
        assertThat(finalObjects(wo.id())).as("final images").isEmpty();
    }

    /** One evidence row, no stray final object, and every image is served through T03. */
    private void assertSubmittedAndReadable(Ready wo, int images) throws Exception {
        assertThat(count("SELECT COUNT(*) FROM wo_evidences WHERE ticket_id = ?", wo.id())).as("evidence rows").isEqualTo(1);
        JsonNode shown = send("GET", "/tickets/" + wo.id(), jwtCd, null).json().path("evidences").get(0).path("images");
        List<String> keys = shown.valueStream().map(n -> n.path("objectKey").asString()).toList();
        assertThat(keys).hasSize(images);
        assertThat(finalObjects(wo.id())).as("final images").containsExactlyInAnyOrderElementsOf(keys);
        for (JsonNode n : shown) {
            HttpResponse<byte[]> got = HTTP.send(HttpRequest.newBuilder(URI.create(n.path("getUrl").asString())).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            assertThat(got.statusCode()).isEqualTo(200);
            assertThat(got.body()).isEqualTo(image);
        }
    }

    private List<String> finalObjects(long ticketId) throws Exception {
        List<String> names = new ArrayList<>();
        for (var item : minio.listObjects(ListObjectsArgs.builder().bucket("wo-it")
                .prefix("final/" + ticketId + "/").recursive(true).build())) {
            names.add(item.get().objectName());
        }
        return names;
    }

    private Ready ready(int images) throws Exception {
        Reply created = send("POST", "/tickets", jwtCd, "{\"title\":\"Cleanup\",\"priority\":\"P2\",\"dueAt\":\""
                + Instant.now().plus(1, ChronoUnit.DAYS) + "\",\"ftUserId\":" + ftId + "}",
                "Idempotency-Key", UUID.randomUUID().toString());
        long id = created.json().path("ticketId").asLong();
        assertThat(send("POST", "/tickets/" + id + "/accept", jwtFt, "{\"expectedVersion\":2}").status()).isEqualTo(200);
        String file = "{\"contentType\":\"image/jpeg\",\"sizeBytes\":" + image.length + "}";
        Reply grants = send("POST", "/tickets/" + id + "/evidence-upload-urls", jwtFt,
                "{\"expectedVersion\":3,\"files\":[" + (images == 1 ? file : file + "," + file) + "]}");
        assertThat(grants.status()).isEqualTo(200);
        List<String> keys = new ArrayList<>();
        for (JsonNode u : grants.json().path("uploads")) {
            HttpResponse<Void> put = HTTP.send(HttpRequest.newBuilder(URI.create(u.path("putUrl").asString()))
                    .header("Content-Type", "image/jpeg").PUT(HttpRequest.BodyPublishers.ofByteArray(image)).build(),
                    HttpResponse.BodyHandlers.discarding());
            assertThat(put.statusCode()).isEqualTo(200);
            keys.add(u.path("objectKey").asString());
        }
        return new Ready(id, keys);
    }

    private List<String> submitTwice(Ready wo) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<Reply>> both = List.of(pool.submit(() -> submit(wo)), pool.submit(() -> submit(wo)));
            List<String> results = new ArrayList<>();
            for (Future<Reply> f : both) {
                Reply r = f.get(30, TimeUnit.SECONDS);
                results.add(r.status() + " " + r.json().path("code").asString(""));
            }
            return results;
        }
    }

    private Reply submit(Ready wo) throws Exception {
        return complete(wo.id(), "{\"expectedVersion\":3,\"imageKeys\":" + objectMapper.writeValueAsString(wo.tmpKeys()) + "}");
    }

    private Reply complete(long id, String body) throws Exception {
        return send("POST", "/tickets/" + id + "/complete", jwtFt, body);
    }

    private static String uuidOf(String key) {
        return key.substring(key.lastIndexOf('/') + 1);
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private JsonNode login(String username, String passwordKey) throws Exception {
        Reply r = send("POST", "/auth/login", null, objectMapper.writeValueAsString(
                Map.of("username", username, "password", envOrFail(passwordKey))));
        assertThat(r.status()).isEqualTo(200);
        return r.json();
    }

    private Reply send(String method, String uri, String jwt, String body, String... headers) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + uri))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json");
        if (jwt != null) {
            b.header("Authorization", "Bearer " + jwt);
        }
        if (headers.length > 0) {
            b.headers(headers);
        }
        HttpResponse<String> res = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(res.statusCode(), objectMapper.readTree(res.body()));
    }
}
