package com.paul.work_order_backend.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.integration.push.PushGateway;
import com.paul.work_order_backend.integration.push.RecordingPushGateway;
import com.paul.work_order_backend.integration.push.PushDeliveryRecord;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
import java.util.concurrent.ThreadPoolExecutor;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.MissingNode;

/**
 * Drives a running application over real HTTP. Every instance creates its own FT users and devices, so push counts are
 * exact and the four sample accounts keep their state.
 */
public final class WoApi implements AutoCloseable {

    public static final ObjectMapper JSON = JsonMapper.builder().build();
    /** Throw-away accounts in WO_IT only. */
    private static final String FT_PASSWORD = "ItOnlyPassword2026!";
    private static final Pattern LEAK = Pattern.compile(
            "ORA-\\d|\\bat [a-z]+\\.[a-z]|Exception|com\\.paul|org\\.(springframework|hibernate)|\\b(SELECT|INSERT|UPDATE|CONSTRAINT)\\b");

    public record Actor(long id, String username, String jwt) {
    }

    public record Upload(String key, String putUrl, String expiresAt) {
    }

    public record Reply(int status, String raw, JsonNode json) {
        public String code() {
            return json.path("code").asString("");
        }

        public List<String> fields() {
            return json.path("fieldErrors").valueStream().map(n -> n.path("field").asString()).toList();
        }

        public long version() {
            return json.path("version").asLong(-1);
        }

        /** For messages: signed links stay out of logs. */
        private String shown() {
            return raw.replaceAll("\\?X-Amz[^\"]*", "?...");
        }

        /** The JSON body, once the status is the expected one. */
        public JsonNode ok(int expected) {
            assertThat(status).as("status of %s", shown()).isEqualTo(expected);
            return json;
        }

        /** An error answer: right status and code, and nothing internal in it. */
        public Reply fails(int expected, String code) {
            assertThat(status + " " + code()).as("answer %s", shown()).isEqualTo(expected + " " + code);
            assertThat(raw).as("internal details").doesNotContainPattern(LEAK);
            if (!"VERSION_CONFLICT".equals(code)) {
                assertThat(json.path("currentVersion").isNull()).as("no version in %s", shown()).isTrue();
            }
            return this;
        }

        public Reply at(String field) {
            assertThat(fields()).as("fields of %s", shown()).containsExactly(field);
            return this;
        }
    }

    public final String run = UUID.randomUUID().toString().substring(0, 8);
    public final JdbcTemplate jdbc;
    private final HttpClient http = HttpClient.newHttpClient();
    private final String baseUrl;
    private final RecordingPushGateway gateway;
    private final ThreadPoolExecutor pushExecutor;
    private Actor admin;
    private Actor cd;

    public WoApi(int port, ApplicationContext app) {
        this.baseUrl = "http://127.0.0.1:" + port;
        this.jdbc = app.getBean(JdbcTemplate.class);
        this.gateway = (RecordingPushGateway) app.getBean(PushGateway.class);
        this.pushExecutor = app.getBean("pushTaskExecutor", ThreadPoolTaskExecutor.class).getThreadPoolExecutor();
    }

    /** Switches off the accounts and devices of this run. */
    @Override
    public void close() {
        jdbc.update("UPDATE user_devices SET is_active = 0, push_token = NULL WHERE device_id LIKE ?", "%-" + run);
        jdbc.update("UPDATE app_users SET is_active = 0 WHERE username LIKE ?", "it.%." + run);
    }

    // ---------------------------------------------------------------- people and devices

    public Actor admin() throws Exception {
        return admin == null ? admin = login("admin.demo", BaseIntegrationIT.envOrFail("SEED_ADMIN_PASSWORD")) : admin;
    }

    public Actor cd() throws Exception {
        return cd == null ? cd = login("cd.demo", BaseIntegrationIT.envOrFail("SEED_CD_PASSWORD")) : cd;
    }

    public Actor newFt(String name) throws Exception {
        String username = "it." + name + "." + run;
        send("POST", "/users", admin(), json(Map.of("username", username, "fullName", "IT " + name, "role", "FT",
                "password", FT_PASSWORD))).ok(201);
        return login(username, FT_PASSWORD);
    }

    /** A new FT with one active device. */
    public Actor newFtWithDevice(String name) throws Exception {
        Actor ft = newFt(name);
        register(ft, device(name), "tok-" + device(name), 1).ok(200);
        return ft;
    }

    public String device(String name) {
        return "dev-" + name + "-" + run;
    }

    public Reply register(Actor ft, String deviceId, String token, long seq) throws Exception {
        return send("POST", "/devices", ft, json(Map.of("deviceId", deviceId, "deviceName", "IT", "platform", "ANDROID",
                "pushToken", token, "registrationSeq", seq)));
    }

    public Reply tryLoginFt(String username) throws Exception {
        return send("POST", "/auth/login", null, json(Map.of("username", username, "password", FT_PASSWORD)));
    }

    private Actor login(String username, String password) throws Exception {
        JsonNode body = send("POST", "/auth/login", null, json(Map.of("username", username, "password", password))).ok(200);
        return new Actor(body.path("user").path("id").asLong(), username, body.path("accessToken").asString());
    }

    // ---------------------------------------------------------------- work orders

    public static String inHours(int hours) {
        return Instant.now().plus(hours, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS).toString();
    }

    public Reply create(String key, String title, String extra, String... headers) throws Exception {
        List<String> all = new ArrayList<>(List.of(headers));
        all.addAll(List.of("Idempotency-Key", key));
        return send("POST", "/tickets", cd(), "{\"title\":\"" + title + "\",\"priority\":\"P2\"" + (extra.isEmpty() ? "" : ",") + extra
                + "}", all.toArray(String[]::new));
    }

    /** N01 with the usual station and code. */
    public Reply alarm(String source, String ticket, String alarmId, String severity, String... headers) throws Exception {
        return send("POST", "/alarms", cd(), json(Map.of("sourceSystem", source, "externalTicketId", ticket, "externalAlarmId", alarmId,
                "alarmCode", "POWER_FAIL", "targetObject", "BTS_HN_01", "severity", severity, "title", "IT " + ticket)), headers);
    }

    /** Version 1 WAITING_CD without an FT, version 2 WAITING_FT with one. */
    public long newTicket(Actor ftOrNull) throws Exception {
        return create(UUID.randomUUID().toString(), "IT " + run, "\"dueAt\":\"" + inHours(24) + "\""
                + (ftOrNull == null ? "" : ",\"ftUserId\":" + ftOrNull.id())).ok(201).path("ticketId").asLong();
    }

    /** Version 3 IN_PROGRESS. */
    public long acceptedTicket(Actor ft) throws Exception {
        long id = newTicket(ft);
        command(ft, id, "accept", 2, "").ok(200);
        return id;
    }

    /** Version 4 PENDING_APPROVAL. */
    public long submittedTicket(Actor ft) throws Exception {
        long id = acceptedTicket(ft);
        command(ft, id, "complete", 3, "\"description\":\"Đã đo điện áp\"").ok(200);
        return id;
    }

    /** {@code rest} holds the body fields after expectedVersion. */
    public Reply command(Actor who, long id, String cmd, long version, String rest, String... headers) throws Exception {
        return send("POST", "/tickets/" + id + "/" + cmd, who, "{\"expectedVersion\":" + version + (rest.isEmpty() ? "" : ",") + rest + "}",
                headers);
    }

    public Reply detail(Actor who, long id) throws Exception {
        return send("GET", "/tickets/" + id, who, null);
    }

    /** Everything a rejected command must leave alone: the row, and the number of events, evidences and pushes. */
    public String state(long id) throws Exception {
        return jdbc.queryForObject("SELECT w.version || '|' || w.status || '|' || w.assignment_no || '|' || w.ft_user_id || '|'"
                + " || w.cd_user_id || '|' || TO_CHAR(w.due_at) || '|' || TO_CHAR(w.closed_at) || '|'"
                + " || (SELECT COUNT(*) FROM wo_events e WHERE e.ticket_id = w.id) || '|'"
                + " || (SELECT COUNT(*) FROM wo_evidences v WHERE v.ticket_id = w.id) FROM work_orders w WHERE w.id = ?",
                String.class, id) + "|" + pushes(id).size();
    }

    public long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    public List<String> actions(long id) {
        return jdbc.queryForList("SELECT action FROM wo_events WHERE ticket_id = ? ORDER BY wo_version", String.class, id);
    }

    /** "TYPE:userId" of each push for the ticket, in order. */
    public List<String> pushes(long ticketId) throws Exception {
        return deliveries(ticketId).stream().map(r -> r.type() + ":" + r.userId()).toList();
    }

    /** A command queues its push before it answers, so an idle executor means that every push has been sent. */
    public List<PushDeliveryRecord> deliveries(long ticketId) throws Exception {
        return allDeliveries().stream().filter(r -> Long.valueOf(ticketId).equals(r.ticketId())).toList();
    }

    public List<PushDeliveryRecord> deliveriesTo(Actor ft) throws Exception {
        return allDeliveries().stream().filter(r -> Long.valueOf(ft.id()).equals(r.userId())).toList();
    }

    private List<PushDeliveryRecord> allDeliveries() throws Exception {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (pushExecutor.getCompletedTaskCount() < pushExecutor.getTaskCount()) {
            assertThat(System.nanoTime()).as("push queue did not empty in 5 s").isLessThan(deadline);
            Thread.sleep(5);
        }
        return gateway.snapshot();
    }

    // ---------------------------------------------------------------- images

    public static byte[] image(String format, int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    public static String file(String contentType, long sizeBytes) {
        return "{\"contentType\":\"" + contentType + "\",\"sizeBytes\":" + sizeBytes + "}";
    }

    public Reply askUpload(Actor ft, long id, long version, String... files) throws Exception {
        return command(ft, id, "evidence-upload-urls", version, "\"files\":[" + String.join(",", files) + "]");
    }

    public Upload grant(Actor ft, long id, long version, String contentType, long sizeBytes) throws Exception {
        JsonNode u = askUpload(ft, id, version, file(contentType, sizeBytes)).ok(200).path("uploads").get(0);
        return new Upload(u.path("objectKey").asString(), u.path("putUrl").asString(), u.path("expiresAt").asString());
    }

    /** T09 and PUT for one JPEG; returns the tmp key. */
    public String upload(Actor ft, long id, long version, byte[] jpeg) throws Exception {
        Upload u = grant(ft, id, version, "image/jpeg", jpeg.length);
        assertThat(put(u.putUrl(), jpeg, "image/jpeg")).as("PUT").isEqualTo(200);
        return u.key();
    }

    public static String keys(String... keys) {
        return "\"imageKeys\":" + JSON.writeValueAsString(keys);
    }

    public int put(String url, byte[] bytes, String contentType) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(url)).header("Content-Type", contentType)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes)).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    public HttpResponse<byte[]> get(String url) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    // ---------------------------------------------------------------- HTTP

    public static String json(Object value) {
        return JSON.writeValueAsString(value);
    }

    public Reply send(String method, String uri, Actor who, String body, String... headers) throws Exception {
        List<String> all = new ArrayList<>(List.of(headers));
        if (who != null) {
            all.addAll(List.of("Authorization", "Bearer " + who.jwt()));
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + uri))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json");
        if (!all.isEmpty()) {
            b.headers(all.toArray(String[]::new));
        }
        HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(res.statusCode(), res.body(),
                res.body().isEmpty() ? MissingNode.getInstance() : JSON.readTree(res.body()));
    }
}
