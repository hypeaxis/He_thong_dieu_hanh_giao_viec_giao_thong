package com.paul.work_order_backend.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** Real HTTP against contracts/openapi.yaml: all 26 APIs answer with a status and a body the contract describes. */
class ContractHttpIT extends BaseIntegrationIT {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String FUTURE = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString();

    /** Every 2xx status of the contract. Written out, so that a lost API or status cannot pass unnoticed. */
    private static final Set<String> ALL_SUCCESSES = Set.of(
            "login 200", "logout 204", "listUsers 200", "createUser 201", "registerDevice 200", "listDevices 200",
            "removeDevice 204", "testPush 202", "getFtHistory 200",
            "createTicket 201", "createTicket 200", "listTickets 200", "getTicket 200", "assign 200", "reject 200",
            "accept 200", "pause 200", "resume 200", "issueUploadUrls 200", "complete 200", "approve 200",
            "receiveAlarm 201", "receiveAlarm 200", "getSummary 200",
            "listSchedules 200", "createSchedule 201", "patchSchedule 200", "runScheduleNow 201", "runScheduleNow 200");

    private final JsonNode contract = YAMLMapper.builder().build().readTree(Path.of("contracts/openapi.yaml").toFile());
    private final Map<String, String> jwt = new HashMap<>();
    private final Map<String, Long> userIds = new HashMap<>();
    private final Set<String> seen = new TreeSet<>();
    private final String run = UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach
    void loginEveryone() throws Exception {
        login("ADMIN", "admin.demo", "SEED_ADMIN_PASSWORD");
        login("CD", "cd.demo", "SEED_CD_PASSWORD");
        login("FT_A", "ft.a", "SEED_FTA_PASSWORD");
        login("FT_B", "ft.b", "SEED_FTB_PASSWORD");
    }

    @Test
    void all26ApisAnswerInsideTheContract() throws Exception {
        accountsAndDevices();
        alarmTicketFromCreationToClosed();
        manualTicketAndSchedule();

        Set<String> inContract = new TreeSet<>();
        OpenApiDiff.operations(contract).values().forEach(op -> op.path("responses").properties().forEach(r -> {
            if (r.getKey().startsWith("2")) {
                inContract.add(op.path("operationId").asString() + " " + r.getKey());
            }
        }));
        assertThat(inContract).as("2xx in the contract").containsExactlyInAnyOrderElementsOf(ALL_SUCCESSES);
        assertThat(seen).as("2xx seen over HTTP").containsExactlyInAnyOrderElementsOf(ALL_SUCCESSES);
        System.out.println("CONTRACT_HTTP seen=" + seen);
    }

    @Test
    void errorBodiesFollowTheContract() throws Exception {
        long id = call("createTicket", 201, "CD", "/tickets", "{\"title\":\"Err " + run + "\",\"priority\":\"P3\",\"dueAt\":\"" + FUTURE + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).path("ticketId").asLong();

        assertThat(error("getTicket", 400, "CD", "/tickets/" + id + "?page=0", null)).isEqualTo("BAD_REQUEST");
        assertThat(error("getTicket", 401, null, "/tickets/" + id, null)).isEqualTo("UNAUTHENTICATED");
        assertThat(error("getSummary", 403, "FT_A", "/dashboard/summary", null)).isEqualTo("FORBIDDEN");
        assertThat(error("getTicket", 404, "FT_A", "/tickets/" + id, null)).isEqualTo("NOT_FOUND");
        assertThat(error("assign", 409, "CD", "/tickets/" + id + "/assign",
                "{\"expectedVersion\":9,\"ftUserId\":" + userIds.get("FT_A") + "}")).isEqualTo("VERSION_CONFLICT");
        assertThat(error("assign", 422, "CD", "/tickets/" + id + "/assign",
                "{\"expectedVersion\":1,\"ftUserId\":" + userIds.get("CD") + "}")).isEqualTo("INVALID_FT");
    }

    /** page has no upper limit in the contract, so page * size may pass the int range: 42949673 * 100 wraps to 4. */
    @ParameterizedTest
    @ValueSource(ints = {42_949_673, Integer.MAX_VALUE})
    void aPageFarPastTheEndIsEmptyAndKeepsTheTotal(int page) throws Exception {
        String today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString();
        long ftA = userIds.get("FT_A");
        Map<String, String> lists = Map.of("listUsers", "/users?", "listDevices", "/users/" + ftA + "/devices?",
                "getFtHistory", "/users/" + ftA + "/history?from=2026-01-01&to=" + today + "&",
                "listTickets", "/tickets?", "listSchedules", "/schedules?");
        for (Map.Entry<String, String> list : lists.entrySet()) {
            JsonNode first = call(list.getKey(), 200, "ADMIN", list.getValue() + "size=100", null);
            JsonNode far = call(list.getKey(), 200, "ADMIN", list.getValue() + "size=100&page=" + page, null);
            assertThat(far.path("items").size()).as(list.getKey()).isZero();
            assertThat(far.path("page").asInt()).as(list.getKey()).isEqualTo(page);
            assertThat(far.path("total").asLong()).as(list.getKey()).isEqualTo(first.path("total").asLong());
        }
    }

    // ---------------------------------------------------------------- the three parts of the main flow

    private void accountsAndDevices() throws Exception {
        call("listUsers", 200, "ADMIN", "/users?size=100", null);
        JsonNode forCd = call("listUsers", 200, "CD", "/users?role=FT&isActive=true", null);
        assertThat(forCd.path("items").size()).isPositive();
        call("createUser", 201, "ADMIN", "/users", "{\"username\":\"ft." + run + "\",\"fullName\":\"FT " + run
                + "\",\"phone\":null,\"role\":\"FT\",\"password\":\"" + UUID.randomUUID() + "\"}");

        JsonNode device = register("A", 1, "\"token-" + run + "\"");
        call("testPush", 202, "ADMIN", "/devices/" + device.path("id").asLong() + "/test-push", "{}");
        call("listDevices", 200, "ADMIN", "/users/" + userIds.get("FT_A") + "/devices?size=100", null);
        call("logout", 204, "FT_A", "/auth/logout", "{\"deviceId\":\"" + device.path("deviceId").asString()
                + "\",\"bindingId\":\"" + device.path("bindingId").asString() + "\"}");
        call("logout", 204, "FT_A", "/auth/logout", "{}");
        JsonNode withoutToken = register("B", 1, "null");
        assertThat(withoutToken.path("hasPushToken").asBoolean()).isFalse();
        call("removeDevice", 204, "ADMIN", "/devices/" + withoutToken.path("id").asLong(), null);
    }

    private void alarmTicketFromCreationToClosed() throws Exception {
        long id = alarm("A1", "MINOR", 201).path("ticketId").asLong();
        assertThat(alarm("A2", "MAJOR", 200).path("version").asLong()).isEqualTo(2);
        String ticket = "/tickets/" + id;
        long a = userIds.get("FT_A");
        long b = userIds.get("FT_B");

        call("assign", 200, "CD", ticket + "/assign", "{\"expectedVersion\":2,\"ftUserId\":" + a + ",\"dueAt\":\"" + FUTURE + "\"}");
        JsonNode receipt = call("reject", 200, "FT_A", ticket + "/reject", "{\"expectedVersion\":3,\"reason\":\"Ngoài địa bàn\"}");
        assertThat(receipt.propertyNames()).as("T05 by FT").containsExactlyInAnyOrder("ticketId", "version", "status");
        call("assign", 200, "CD", ticket + "/assign", "{\"expectedVersion\":4,\"ftUserId\":" + b + "}");
        call("accept", 200, "FT_B", ticket + "/accept", "{\"expectedVersion\":5}");
        call("pause", 200, "FT_B", ticket + "/pause", "{\"expectedVersion\":6,\"reason\":\"Chờ cấp điện\"}");
        call("resume", 200, "FT_B", ticket + "/resume", "{\"expectedVersion\":7}");

        byte[] jpeg = jpeg();
        JsonNode grant = call("issueUploadUrls", 200, "FT_B", ticket + "/evidence-upload-urls",
                "{\"expectedVersion\":8,\"files\":[{\"contentType\":\"image/jpeg\",\"sizeBytes\":" + jpeg.length + "}]}")
                .path("uploads").get(0);
        HttpResponse<Void> put = HTTP.send(HttpRequest.newBuilder(URI.create(grant.path("putUrl").asString()))
                .header("Content-Type", grant.path("headers").path("Content-Type").asString())
                .PUT(BodyPublishers.ofByteArray(jpeg)).build(), BodyHandlers.discarding());
        assertThat(put.statusCode()).isEqualTo(200);
        call("complete", 200, "FT_B", ticket + "/complete", "{\"expectedVersion\":8,\"description\":null,\"imageKeys\":[\""
                + grant.path("objectKey").asString() + "\"]}");
        call("approve", 200, "CD", ticket + "/approve",
                "{\"expectedVersion\":9,\"decision\":\"not_ok\",\"reason\":\"Chụp rõ cầu dao\",\"ftUserId\":" + b + "}");
        call("accept", 200, "FT_B", ticket + "/accept", "{\"expectedVersion\":10}");
        call("complete", 200, "FT_B", ticket + "/complete", "{\"expectedVersion\":11,\"description\":\"Đã khắc phục\"}");
        call("approve", 200, "CD", ticket + "/approve", "{\"expectedVersion\":12,\"decision\":\"ok\"}");

        JsonNode detail = call("getTicket", 200, "CD", ticket, null);
        assertThat(detail.path("alarms").size()).isEqualTo(2);
        assertThat(detail.path("evidences").size()).isEqualTo(2);
        assertThat(detail.path("evidences").get(1).path("images").size()).isEqualTo(1);
        assertThat(detail.path("events").get(0).path("fromStatus").isNull()).isTrue();
        call("listTickets", 200, "ADMIN", "/tickets?status=CLOSED,REJECTED_BY_CD&source=ALARM&sort=createdAt,desc&size=100", null);
        call("listTickets", 200, "FT_B", "/tickets?sort=priority,asc", null);
        String today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString();
        JsonNode history = call("getFtHistory", 200, "CD", "/users/" + b + "/history?from=" + today + "&to=" + today + "&size=100", null);
        assertThat(history.path("items").size()).isPositive();
        call("getSummary", 200, "CD", "/dashboard/summary", null);
    }

    private void manualTicketAndSchedule() throws Exception {
        String key = UUID.randomUUID().toString();
        String body = "{\"title\":\"Tay " + run + "\",\"priority\":\"P2\",\"dueAt\":\"" + FUTURE + "\"}";
        JsonNode created = call("createTicket", 201, "CD", "/tickets", body, "Idempotency-Key", key);
        call("createTicket", 200, "CD", "/tickets", body, "Idempotency-Key", key);
        JsonNode rejected = call("reject", 200, "CD", "/tickets/" + created.path("ticketId").asLong() + "/reject",
                "{\"expectedVersion\":1,\"reason\":\"Tạo nhầm\"}");
        assertThat(rejected.propertyNames()).as("T05 by CD").containsExactlyInAnyOrderElementsOf(created.propertyNames());

        JsonNode schedule = call("createSchedule", 201, "ADMIN", "/schedules", "{\"title\":\"Lịch " + run
                + "\",\"priority\":\"P3\",\"ftUserId\":" + userIds.get("FT_A")
                + ",\"durationMinutes\":60,\"cronExpr\":\"0 0 3 * * *\",\"isActive\":true}");
        String path = "/schedules/" + schedule.path("id").asLong();
        JsonNode off = call("patchSchedule", 200, "ADMIN", path, "{\"expectedVersion\":1,\"isActive\":false}");
        assertThat(off.path("nextRunAt").isNull()).isTrue();
        call("listSchedules", 200, "ADMIN", "/schedules?size=100", null);
        String runKey = UUID.randomUUID().toString();
        call("runScheduleNow", 201, "ADMIN", path + "/run-now", "{}", "Idempotency-Key", runKey);
        call("runScheduleNow", 200, "ADMIN", path + "/run-now", "{}", "Idempotency-Key", runKey);
    }

    // ---------------------------------------------------------------- helpers

    private void login(String who, String username, String passwordKey) throws Exception {
        JsonNode res = call("login", 200, null, "/auth/login",
                objectMapper.writeValueAsString(Map.of("username", username, "password", envOrFail(passwordKey))));
        jwt.put(who, res.path("accessToken").asString());
        userIds.put(who, res.path("user").path("id").asLong());
    }

    private JsonNode register(String suffix, int seq, String token) throws Exception {
        return call("registerDevice", 200, "FT_A", "/devices", "{\"deviceId\":\"contract-" + run + suffix
                + "\",\"deviceName\":\"ContractHttpIT\",\"platform\":\"ANDROID\",\"pushToken\":" + token + ",\"registrationSeq\":" + seq + "}");
    }

    private JsonNode alarm(String alarmId, String severity, int status) throws Exception {
        return call("receiveAlarm", status, "CD", "/alarms", "{\"sourceSystem\":\"GNOC\",\"externalTicketId\":\"00042-" + run
                + "\",\"externalAlarmId\":\"" + alarmId + "\",\"alarmCode\":\"POWER_FAIL\",\"targetObject\":\"BTS_HN_01\",\"severity\":\""
                + severity + "\",\"title\":\"Mất nguồn BTS\"}");
    }

    /** A successful call: the body sent and the body received must both be valid in the contract. */
    private JsonNode call(String operationId, int status, String who, String uri, String body, String... headers) throws Exception {
        JsonNode operation = operation(operationId).getValue();
        if (body != null) {
            assertThat(ContractSchema.problems(contract, jsonSchema(operation.path("requestBody")), objectMapper.readTree(body)))
                    .as("request of " + operationId).isEmpty();
        }
        JsonNode answer = exchange(operationId, status, who, uri, body, headers);
        seen.add(operationId + " " + status);
        return answer;
    }

    private String error(String operationId, int status, String who, String uri, String body) throws Exception {
        return exchange(operationId, status, who, uri, body).path("code").asString();
    }

    private JsonNode exchange(String operationId, int status, String who, String uri, String body, String... headers) throws Exception {
        Map.Entry<String, JsonNode> operation = operation(operationId);
        String method = operation.getKey().split(" ")[0];
        assertThat(URI.create(uri).getPath()).as("path of " + operationId)
                .matches(operation.getKey().split(" ")[1].replace("{id}", "\\d+"));
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + uri))
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        if (who != null) {
            request.header("Authorization", "Bearer " + jwt.get(who));
        }
        if (headers.length > 0) {
            request.headers(headers);
        }
        HttpResponse<String> response = HTTP.send(request.build(), BodyHandlers.ofString());
        String where = operationId + " " + response.statusCode();
        assertThat(response.statusCode()).as(operationId).isEqualTo(status);

        JsonNode described = OpenApiDiff.resolve(contract, operation.getValue().path("responses").path(String.valueOf(status)));
        assertThat(described.isObject()).as(where + " is in the contract").isTrue();
        if (!described.has("content")) {
            assertThat(response.body()).as(where + " has no body").isEmpty();
            return null;
        }
        assertThat(response.headers().firstValue("Content-Type").orElse("")).as(where).startsWith("application/json");
        JsonNode json = objectMapper.readTree(response.body());
        assertThat(ContractSchema.problems(contract, jsonSchema(described), json)).as("response of " + where).isEmpty();
        return json;
    }

    private Map.Entry<String, JsonNode> operation(String operationId) {
        return OpenApiDiff.operations(contract).entrySet().stream()
                .filter(e -> e.getValue().path("operationId").asString().equals(operationId)).findFirst().orElseThrow();
    }

    private static JsonNode jsonSchema(JsonNode owner) {
        return owner.path("content").path("application/json").path("schema");
    }

    private static byte[] jpeg() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB), "jpg", out);
        return out.toByteArray();
    }
}
