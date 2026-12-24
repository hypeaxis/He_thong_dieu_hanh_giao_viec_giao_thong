package com.paul.work_order_backend.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Input rules of docs/wo-be/04-API-CONTRACT.md sections 1, 3 and 8 (F01: BE-001, BE-004, AUD-08, AUD-15; F02: BE-010). */
class InputValidationIT extends BaseIntegrationIT {

    private static final String JSON = "application/json";
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @Autowired
    private JdbcTemplate jdbc;

    private String run;
    private String jwtAdmin;
    private String jwtCd;
    private String jwtFt;
    private long ftId;

    private record Reply(int status, String type, String raw, JsonNode json) {
        String code() {
            return json.path("code").asString();
        }

        List<String> fields() {
            return json.path("fieldErrors").valueStream().map(n -> n.path("field").asString()).toList();
        }
    }

    @BeforeEach
    void loginAll() throws Exception {
        run = UUID.randomUUID().toString().substring(0, 8);
        jwtAdmin = login("admin.demo", "SEED_ADMIN_PASSWORD").path("accessToken").asString();
        jwtCd = login("cd.demo", "SEED_CD_PASSWORD").path("accessToken").asString();
        JsonNode ft = login("ft.a", "SEED_FTA_PASSWORD");
        jwtFt = ft.path("accessToken").asString();
        ftId = ft.path("user").path("id").asLong();
    }

    /** Keeps devices of a failed run from receiving pushes in other tests. */
    @AfterEach
    void releaseDevices() {
        jdbc.update("UPDATE user_devices SET is_active = 0, push_token = NULL WHERE device_name = 'InputValidationIT'");
    }

    // ---------------------------------------------------------------- BE-001

    @Test
    void be001_q05_fractionalStringOrBooleanSeqIs400AndWritesNothing() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        for (String seq : List.of("1.5", "12.9", "12.0", "1e3", "\"12\"", "true", "100000000000000000000.5", "\"100000000000000000000\"")) {
            String device = "seq-bad-" + UUID.randomUUID();
            Reply r = post("/devices", jwtFt, device(device, "ANDROID", "\"tok-" + device + "\"", seq));
            expectBadRequest(soft, r, "A05 registrationSeq=" + seq);
            soft.assertThat(deviceRows(device)).as("rows for registrationSeq=" + seq).isZero();
        }
        soft.assertAll();
    }

    @Test
    void be001_q05_missingOrOutOfRangeSeqIs422AndBoundsAreAccepted() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        for (String seq : List.of("null", "0", "-1", "1000000000000000",
                "9223372036854775807", "9223372036854775808", "-9223372036854775809", "100000000000000000000")) {
            String device = "seq-range-" + UUID.randomUUID();
            Reply r = post("/devices", jwtFt, device(device, "ANDROID", "\"tok-" + device + "\"", seq));
            expectValidation(soft, r, "registrationSeq", "A05 registrationSeq=" + seq);
            soft.assertThat(deviceRows(device)).as("rows for registrationSeq=" + seq).isZero();
        }
        String noSeq = "seq-none-" + run;
        expectValidation(soft, post("/devices", jwtFt, "{\"deviceId\":\"" + noSeq
                + "\",\"deviceName\":\"InputValidationIT\",\"platform\":\"ANDROID\",\"pushToken\":null}"),
                "registrationSeq", "A05 without registrationSeq");
        for (String seq : List.of("1", "999999999999999")) {
            Reply r = post("/devices", jwtFt, device("seq-ok-" + UUID.randomUUID(), "ANDROID", "null", seq));
            soft.assertThat(r.status()).as("A05 registrationSeq=" + seq).isEqualTo(200);
            removeDevice(r);
        }
        soft.assertAll();
    }

    @Test
    void be001_fractionalIntegersAre400OnOtherCommands() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        expectBadRequest(soft, post("/tickets/1/accept", jwtFt, "{\"expectedVersion\":1.5}"), "T06 expectedVersion");
        expectBadRequest(soft, post("/tickets/1/evidence-upload-urls", jwtFt,
                "{\"expectedVersion\":1,\"files\":[{\"contentType\":\"image/jpeg\",\"sizeBytes\":1.5}]}"), "T09 sizeBytes");
        String title = "Frac-" + run;
        expectBadRequest(soft, post("/schedules", jwtAdmin, schedule(title, "\"P3\"", "1.5")), "L02 durationMinutes");
        soft.assertThat(count("SELECT COUNT(*) FROM schedules WHERE title = ?", title)).isZero();
        soft.assertAll();
    }

    // ---------------------------------------------------------------- BE-004: enum

    @Test
    void be004_unknownJsonEnumIs422AtThatField() throws Exception {
        long scheduleId = createInactiveSchedule();
        SoftAssertions soft = new SoftAssertions();
        String device = "enum-" + run;
        expectValidation(soft, post("/devices", jwtFt, device(device, "IOS", "null", "1")), "platform", "A05 platform");
        soft.assertThat(deviceRows(device)).isZero();
        expectValidation(soft, post("/users", jwtAdmin, user("enum." + run, "\"BOSS\"")), "role", "A04 role");
        expectValidation(soft, createTicket(UUID.randomUUID().toString(), ticket("\"P9\"")), "priority", "T01 priority");
        expectValidation(soft, createTicket(UUID.randomUUID().toString(), ticket("\"p1\"")), "priority", "T01 lower case");
        expectValidation(soft, createTicket(UUID.randomUUID().toString(), ticket("\"\"")), "priority", "T01 empty");
        expectValidation(soft, post("/alarms", jwtCd, alarm("ENUM-" + run, "\"HUGE\"")), "severity", "N01 severity");
        expectValidation(soft, post("/schedules", jwtAdmin, schedule("Enum-" + run, "\"P9\"", "60")), "priority", "L02 priority");
        expectValidation(soft, patch(scheduleId, "{\"expectedVersion\":1,\"priority\":\"P9\"}"), "priority", "L03 priority");
        soft.assertThat(count("SELECT COUNT(*) FROM work_orders WHERE external_ticket_id = ?", "ENUM-" + run)).isZero();
        soft.assertThat(scheduleVersion(scheduleId)).isEqualTo(1L);
        soft.assertAll();
    }

    @Test
    void be004_wrongJsonTypeStays400() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        for (String bad : List.of("1", "true", "{}", "[]", "1.5")) {
            expectBadRequest(soft, createTicket(UUID.randomUUID().toString(), ticket(bad)), "T01 priority=" + bad);
        }
        for (String bad : List.of("5", "1.5", "true")) {
            expectBadRequest(soft, post("/devices", jwtFt, device("type-" + run, "ANDROID", bad, "1")), "A05 pushToken=" + bad);
        }
        expectBadRequest(soft, post("/alarms", jwtCd, alarm("X", "\"MAJOR\"").replace("\"X\"", "42")), "N01 externalTicketId=42");
        soft.assertThat(deviceRows("type-" + run)).isZero();
        expectBadRequest(soft, post("/alarms", jwtCd, "{\"sourceSystem\":"), "broken JSON");
        expectBadRequest(soft, post("/tickets/1/accept", jwtFt, "{\"expectedVersion\":1,\"extra\":1}"), "unknown property");
        soft.assertAll();
    }

    // ---------------------------------------------------------------- BE-004: absent, null, blank

    @Test
    void be004_a05PushTokenKeyMustBePresentButMayBeNull() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        String missing = "tok-missing-" + run;
        expectValidation(soft, post("/devices", jwtFt, "{\"deviceId\":\"" + missing
                + "\",\"deviceName\":\"InputValidationIT\",\"platform\":\"ANDROID\",\"registrationSeq\":1}"), "pushToken", "A05 without pushToken");
        soft.assertThat(deviceRows(missing)).isZero();
        expectValidation(soft, post("/devices", jwtFt, device("tok-empty-" + run, "ANDROID", "\"\"", "1")),
                "pushToken", "A05 empty pushToken");

        Reply ok = post("/devices", jwtFt, device("tok-null-" + run, "ANDROID", "null", "1"));
        soft.assertThat(ok.status()).as("A05 pushToken null").isEqualTo(200);
        soft.assertThat(ok.json().path("hasPushToken").asBoolean()).isFalse();
        removeDevice(ok);
        soft.assertAll();
    }

    @Test
    void be004_l03RejectsExplicitNullEvenBesideAValidChange() throws Exception {
        long id = createInactiveSchedule();
        SoftAssertions soft = new SoftAssertions();
        for (String field : List.of("title", "priority", "ftUserId", "durationMinutes", "cronExpr")) {
            expectValidation(soft, patch(id, "{\"expectedVersion\":1,\"isActive\":false,\"" + field + "\":null}"),
                    field, "L03 " + field + "=null");
        }
        expectValidation(soft, patch(id, "{\"expectedVersion\":1,\"title\":\"X\",\"isActive\":null}"),
                "isActive", "L03 isActive=null");
        for (String unknown : List.of("active", "explicitNulls", "version")) {
            expectBadRequest(soft, patch(id, "{\"expectedVersion\":1,\"title\":\"X\",\"" + unknown + "\":true}"),
                    "L03 unknown field " + unknown);
        }
        soft.assertThat(scheduleVersion(id)).as("version after rejected patches").isEqualTo(1L);

        Reply ok = patch(id, "{\"expectedVersion\":1,\"title\":\"Renamed " + run + "\",\"priority\":\"P1\"}");
        soft.assertThat(ok.status()).as("valid L03").isEqualTo(200);
        soft.assertThat(ok.json().path("title").asString()).isEqualTo("Renamed " + run);
        soft.assertThat(ok.json().path("priority").asString()).isEqualTo("P1");
        soft.assertThat(ok.json().path("durationMinutes").asInt()).isEqualTo(60);
        soft.assertThat(ok.json().path("version").asLong()).isEqualTo(2L);
        soft.assertAll();
    }

    @Test
    void be004_a02AcceptsOnlyEmptyObjectOrAFullPair() throws Exception {
        String device = "logout-" + run;
        Reply registered = post("/devices", jwtFt, device(device, "ANDROID", "\"tok-" + device + "\"", "1"));
        assertThat(registered.status()).isEqualTo(200);
        String binding = registered.json().path("bindingId").asString();

        SoftAssertions soft = new SoftAssertions();
        Map<String, String> bad = new LinkedHashMap<>();
        bad.put("{\"deviceId\":\" \",\"bindingId\":\" \"}", "deviceId");
        bad.put("{\"deviceId\":\"" + device + "\"}", "bindingId");
        bad.put("{\"bindingId\":\"" + binding + "\"}", "deviceId");
        bad.put("{\"deviceId\":\"" + device + "\",\"bindingId\":\"\"}", "bindingId");
        bad.put("{\"deviceId\":\"" + device + "\",\"bindingId\":null}", "bindingId");
        bad.put("{\"deviceId\":null,\"bindingId\":null}", "deviceId");
        for (Map.Entry<String, String> e : bad.entrySet()) {
            Reply r = post("/auth/logout", jwtFt, e.getKey());
            soft.assertThat(r.status()).as("A02 " + e.getKey()).isEqualTo(422);
            soft.assertThat(r.code()).as("A02 " + e.getKey()).isEqualTo("VALIDATION_ERROR");
            soft.assertThat(r.fields()).as("A02 " + e.getKey()).contains(e.getValue());
        }
        soft.assertThat(post("/auth/logout", jwtFt, "{}").status()).as("A02 {}").isEqualTo(204);
        soft.assertThat(activeDeviceRows(device)).as("binding untouched so far").isEqualTo(1);
        soft.assertThat(post("/auth/logout", jwtFt,
                "{\"deviceId\":\"" + device + "\",\"bindingId\":\"" + binding + "\"}").status()).isEqualTo(204);
        soft.assertThat(activeDeviceRows(device)).as("binding revoked by full pair").isZero();
        soft.assertAll();
    }

    @Test
    void be004_l03RuntimeSchemaExposesOnlyContractFields() throws Exception {
        JsonNode schema = get("/v3/api-docs", null).json().path("components").path("schemas").path("PatchScheduleRequest");
        assertThat(schema.path("properties").propertyNames()).containsExactlyInAnyOrder("expectedVersion", "title",
                "priority", "ftUserId", "durationMinutes", "cronExpr", "isActive");
        assertThat(schema.path("required").valueStream().map(JsonNode::asString)).containsExactly("expectedVersion");
    }

    // ---------------------------------------------------------------- BE-004: query

    @Test
    void be004_unknownQueryParameterIs400AndDocumentedOnesWork() throws Exception {
        String history = "/users/" + ftId + "/history?from=2026-12-01&to=2026-12-31";
        SoftAssertions soft = new SoftAssertions();
        for (String uri : List.of("/users?rol=FT", "/users/" + ftId + "/devices?sort=id", history + "&ticketId=1",
                "/tickets?ftId=999", "/tickets?Status=CLOSED", "/dashboard/summary?foo=1", "/dashboard/summary?page=0",
                "/schedules?isActive=true", "/tickets/1?page=0", "/tickets/1?foo")) {
            expectBadRequest(soft, get(uri, jwtAdmin), "GET " + uri);
        }
        for (String uri : List.of("/users?role=FT&isActive=true&page=0&size=20",
                "/users/" + ftId + "/devices?page=0&size=20", history + "&page=0&size=20",
                "/tickets?status=WAITING_CD,CLOSED&source=MANUAL&priority=P1&ftUserId=" + ftId
                        + "&woCode=WO&overdue=true&sort=priority,asc&page=0&size=20",
                "/tickets?sort=createdAt,desc", "/dashboard/summary", "/schedules?page=0&size=20")) {
            soft.assertThat(get(uri, jwtAdmin).status()).as("GET " + uri).isEqualTo(200);
        }
        for (String uri : List.of("/tickets?status=ABC", "/tickets?priority=P9", "/tickets?source=X", "/users?role=BOSS",
                "/tickets?page=-1", "/tickets?size=0", "/tickets?size=101", "/tickets?sort=title,asc")) {
            expectBadRequest(soft, get(uri, jwtAdmin), "GET " + uri);
        }
        soft.assertAll();
    }

    @Test
    void authAndRoleAreCheckedBeforeInput() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        soft.assertThat(get("/tickets?foo=1", null).status()).as("no JWT, bad query").isEqualTo(401);
        soft.assertThat(get("/dashboard/summary?foo=1", jwtFt).status()).as("FT on D01, bad query").isEqualTo(403);
        soft.assertThat(post("/devices", null, "{").status()).as("no JWT, bad JSON").isEqualTo(401);
        soft.assertThat(post("/devices", jwtCd, device("role-" + run, "IOS", "null", "1")).status())
                .as("CD on A05, bad enum").isEqualTo(403);
        soft.assertThat(send("POST", "/devices", jwtCd, "text/plain", "x").status())
                .as("CD on A05, bad content type").isEqualTo(403);
        soft.assertThat(get("/v3/api-docs", null).status()).as("docs still reachable").isEqualTo(200);
        soft.assertAll();
    }

    // ---------------------------------------------------------------- AUD-08

    @Test
    void aud08_wrongOrMissingContentTypeIs400() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        String body = device("ctype-" + run, "ANDROID", "null", "1");
        for (String type : new String[] {"text/plain", "application/xml", "application/x-www-form-urlencoded", null}) {
            Reply r = send("POST", "/devices", jwtFt, type, body);
            expectBadRequest(soft, r, "Content-Type=" + type);
            soft.assertThat(r.json().path("traceId").asString()).as("traceId, Content-Type=" + type).isNotBlank();
        }
        Reply xml = send("POST", "/devices", jwtFt, "application/xml", "<r><deviceId>ctype-" + run
                + "</deviceId><deviceName>InputValidationIT</deviceName><platform>ANDROID</platform>"
                + "<pushToken>t</pushToken><registrationSeq>1</registrationSeq></r>");
        expectBadRequest(soft, xml, "well-formed XML body");
        soft.assertThat(deviceRows("ctype-" + run)).isZero();
        Reply browser = send("GET", "/dashboard/summary", jwtCd, null, null, "Accept", "application/xml;q=0.9,*/*;q=0.8");
        soft.assertThat(browser.status()).as("browser Accept").isEqualTo(200);
        soft.assertThat(browser.type()).as("browser Accept").startsWith(JSON);
        Reply xmlOnly = send("GET", "/dashboard/summary", jwtCd, null, null, "Accept", "application/xml");
        expectBadRequest(soft, xmlOnly, "Accept: application/xml");
        Reply ok = send("POST", "/devices", jwtFt, "application/json;charset=UTF-8", body);
        soft.assertThat(ok.status()).as("JSON with charset").isEqualTo(200);
        removeDevice(ok);
        soft.assertAll();
    }

    // ---------------------------------------------------------------- AUD-15

    @Test
    void aud15_idempotencyKeyMustBeAFull36CharacterUuid() throws Exception {
        long scheduleId = createInactiveSchedule();
        SoftAssertions soft = new SoftAssertions();
        long before = count("SELECT COUNT(*) FROM work_orders WHERE title = ? OR schedule_id = ?", "WO " + run, scheduleId);
        String full = UUID.randomUUID().toString();
        for (String key : new String[] {null, " ", "1-1-1-1-1", full.substring(1), full + "0", full.replace("-", ""),
                "zzzzzzzz" + full.substring(8)}) {
            expectBadRequest(soft, createTicket(key, ticket("\"P2\"")), "T01 key=" + key);
            expectBadRequest(soft, runNow(scheduleId, key), "L04 key=" + key);
        }
        soft.assertThat(count("SELECT COUNT(*) FROM work_orders WHERE title = ? OR schedule_id = ?", "WO " + run, scheduleId))
                .as("no WO created by bad keys").isEqualTo(before);

        String body = ticket("\"P2\"");
        Reply first = createTicket(full.toUpperCase(Locale.ROOT), body);
        Reply again = createTicket(full, body);
        soft.assertThat(first.status()).isEqualTo(201);
        soft.assertThat(again.status()).isEqualTo(200);
        soft.assertThat(again.json().path("ticketId").asLong()).isEqualTo(first.json().path("ticketId").asLong());
        soft.assertThat(runNow(scheduleId, full.toUpperCase(Locale.ROOT)).status()).isEqualTo(201);
        soft.assertThat(runNow(scheduleId, full).status()).isEqualTo(200);
        soft.assertAll();
    }

    /** R03 BE-002: a bad key is a syntax error, so it is reported before the body's 422. */
    @Test
    void be002_badIdempotencyKeyIs400BeforeTheBodyIsChecked() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        for (String key : new String[] {null, " ", "1-1-1-1-1"}) {
            expectBadRequest(soft, createTicket(key, "{\"priority\":\"P2\"}"), "T01 without title, key=" + key);
            expectBadRequest(soft, createTicket(key, ticket("\"P9\"")), "T01 unknown priority, key=" + key);
        }
        expectValidation(soft, createTicket(UUID.randomUUID().toString(), ticket("\"P9\"")), "priority", "control: good key");
        Reply wrongRole = send("POST", "/tickets", jwtFt, JSON, "{}", "Idempotency-Key", "bad");
        soft.assertThat(wrongRole.status()).as("role before key").isEqualTo(403);
        Reply unused = send("POST", "/alarms", jwtCd, JSON, alarm("KEY-" + run, "\"MAJOR\""), "Idempotency-Key", "bad");
        soft.assertThat(unused.status()).as("N01 takes no key, so the header is ignored").isEqualTo(201);
        soft.assertAll();
    }

    // ---------------------------------------------------------------- BE-021

    /** The upper case of one sharp s is two letters, so the length counts after the change. */
    @Test
    void be021_sourceSystemLengthIsCheckedInUpperCase() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        for (String source : List.of("\u00df".repeat(21), "\u00df".repeat(40), "x".repeat(41))) {
            expectValidation(soft, post("/alarms", jwtCd, alarm("SRC-" + run, "\"MAJOR\"").replace("GNOC", source)),
                    "sourceSystem", "N01 sourceSystem=" + source);
        }
        soft.assertThat(count("SELECT COUNT(*) FROM work_orders WHERE external_ticket_id = ?", "SRC-" + run)).isZero();
        for (String source : List.of("\u00df".repeat(20), "x".repeat(40))) {
            Reply r = post("/alarms", jwtCd, alarm("SRC-" + UUID.randomUUID(), "\"MAJOR\"").replace("GNOC", source));
            soft.assertThat(r.status()).as("N01 sourceSystem=" + source).isEqualTo(201);
        }
        soft.assertAll();
    }

    // ---------------------------------------------------------------- BE-010

    @Test
    void be010_dueAtMustBeAnIsoStringWithOffset() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        for (String bad : List.of("1798700000", "1798700000000", "1798700000.5", "\"1798700000\"", "\"\"", "true",
                "\"2027-01-01T10:00:00\"", "\"9999-12-31T23:59:59-18:00\"", "\"+12000-01-01T00:00:00Z\"")) {
            String t01 = "Han-" + UUID.randomUUID();
            expectBadRequest(soft, createTicket(UUID.randomUUID().toString(), due(t01, bad)), "T01 dueAt=" + bad);
            soft.assertThat(count("SELECT COUNT(*) FROM work_orders WHERE title = ?", t01)).as("WO of T01 dueAt=" + bad).isZero();

            long id = alarmTicket();
            expectBadRequest(soft, assign(id, ",\"dueAt\":" + bad), "T04 dueAt=" + bad);
            soft.assertThat(jdbc.queryForObject("SELECT version || ' ' || status FROM work_orders WHERE id = ?", String.class, id))
                    .as("WO after T04 dueAt=" + bad).isEqualTo("1 WAITING_CD");
        }
        soft.assertAll();
    }

    @Test
    void be010_dueAtWithAnotherOffsetIsTheSameInstantInUtc() throws Exception {
        OffsetDateTime due = OffsetDateTime.now(ZoneOffset.ofHours(7)).plusDays(2).truncatedTo(ChronoUnit.SECONDS);
        String utc = due.toInstant().toString();
        String key = UUID.randomUUID().toString();
        Reply created = createTicket(key, due("Han-" + run, "\"" + due.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME) + "\""));
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.json().path("dueAt").asString()).isEqualTo(utc);
        long id = created.json().path("ticketId").asLong();

        for (String same : List.of(due.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME), utc)) {
            Reply replay = createTicket(key, due("Han-" + run, "\"" + same + "\""));
            assertThat(replay.status()).as("replay with " + same).isEqualTo(200);
            assertThat(replay.json().path("ticketId").asLong()).as("replay with " + same).isEqualTo(id);
            assertThat(replay.json().path("dueAt").asString()).as("replay with " + same).isEqualTo(utc);
        }

        for (Reply assigned : List.of(assign(id, ""),
                assign(alarmTicket(), ",\"dueAt\":\"" + due.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME) + "\""))) {
            assertThat(assigned.status()).as("T04 without, then with dueAt").isEqualTo(200);
            assertThat(assigned.json().path("dueAt").asString()).isEqualTo(utc);
        }
    }
    // ---------------------------------------------------------------- contract fixtures stay valid

    @Test
    void validContractFixturesAreStillAccepted() throws Exception {
        JsonNode auth = objectMapper.readTree(Path.of("contracts/fixtures/valid/auth-devices.json").toFile());
        ObjectNode device = (ObjectNode) auth.path("registerDeviceRequest").deepCopy();
        device.put("deviceId", "fixture-" + run).put("pushToken", "mock-" + run);
        Reply registered = post("/devices", jwtFt, device.toString());
        assertThat(registered.status()).isEqualTo(200);

        ObjectNode logout = (ObjectNode) auth.path("logoutWithDevice").deepCopy();
        logout.put("deviceId", "fixture-" + run).put("bindingId", registered.json().path("bindingId").asString());
        assertThat(post("/auth/logout", jwtFt, logout.toString()).status()).isEqualTo(204);
        assertThat(activeDeviceRows("fixture-" + run)).isZero();
        assertThat(post("/auth/logout", jwtFt, auth.path("logoutSessionOnly").toString()).status()).isEqualTo(204);

        JsonNode alarms = objectMapper.readTree(
                Path.of("contracts/fixtures/valid/alarms-history-schedules-summary.json").toFile());
        int expected = 201;
        for (String name : List.of("alarmNewLeadingZero", "alarmUpgradePriority", "alarmDuplicateReplay")) {
            ObjectNode alarm = (ObjectNode) alarms.path(name).deepCopy();
            alarm.put("externalTicketId", alarm.path("externalTicketId").asString() + "-" + run);
            assertThat(post("/alarms", jwtCd, alarm.toString()).status()).as(name).isEqualTo(expected);
            expected = 200;
        }
    }

    // ---------------------------------------------------------------- helpers

    private void expectBadRequest(SoftAssertions soft, Reply r, String what) {
        soft.assertThat(r.status()).as(what).isEqualTo(400);
        soft.assertThat(r.code()).as(what).isEqualTo("BAD_REQUEST");
        noLeak(soft, r, what);
    }

    private void expectValidation(SoftAssertions soft, Reply r, String field, String what) {
        soft.assertThat(r.status()).as(what).isEqualTo(422);
        soft.assertThat(r.code()).as(what).isEqualTo("VALIDATION_ERROR");
        soft.assertThat(r.fields()).as(what).containsExactly(field);
        noLeak(soft, r, what);
    }

    private void noLeak(SoftAssertions soft, Reply r, String what) {
        soft.assertThat(r.raw()).as(what).doesNotContain("com.paul", "tools.jackson", "Exception", "java.");
    }

    private static String device(String deviceId, String platform, String pushToken, String seq) {
        return "{\"deviceId\":\"" + deviceId + "\",\"deviceName\":\"InputValidationIT\",\"platform\":\"" + platform
                + "\",\"pushToken\":" + pushToken + ",\"registrationSeq\":" + seq + "}";
    }

    private static String user(String username, String role) {
        return "{\"username\":\"" + username + "\",\"fullName\":\"F\",\"role\":" + role
                + ",\"password\":\"" + UUID.randomUUID() + "\"}";
    }

    private String ticket(String priority) {
        String due = Instant.now().plus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS).toString();
        return "{\"title\":\"WO " + run + "\",\"priority\":" + priority + ",\"dueAt\":\"" + due + "\"}";
    }

    private static String due(String title, String dueAt) {
        return "{\"title\":\"" + title + "\",\"priority\":\"P2\",\"dueAt\":" + dueAt + "}";
    }
    private static String alarm(String externalTicketId, String severity) {
        return "{\"sourceSystem\":\"GNOC\",\"externalTicketId\":\"" + externalTicketId
                + "\",\"externalAlarmId\":\"A1\",\"alarmCode\":\"POWER_FAIL\",\"targetObject\":\"BTS\",\"severity\":"
                + severity + ",\"title\":\"T\"}";
    }

    private String schedule(String title, String priority, String duration) {
        return "{\"title\":\"" + title + "\",\"priority\":" + priority + ",\"ftUserId\":" + ftId
                + ",\"durationMinutes\":" + duration + ",\"cronExpr\":\"0 0 3 * * *\",\"isActive\":false}";
    }

    private long createInactiveSchedule() throws Exception {
        Reply r = post("/schedules", jwtAdmin, schedule("Lich " + UUID.randomUUID(), "\"P3\"", "60"));
        assertThat(r.status()).isEqualTo(201);
        return r.json().path("id").asLong();
    }

    private void removeDevice(Reply registered) throws Exception {
        if (registered.status() == 200) {
            assertThat(send("DELETE", "/devices/" + registered.json().path("id").asLong(), jwtAdmin, null, null).status())
                    .isEqualTo(204);
        }
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long deviceRows(String deviceId) {
        return count("SELECT COUNT(*) FROM user_devices WHERE device_id = ?", deviceId);
    }

    private long activeDeviceRows(String deviceId) {
        return count("SELECT COUNT(*) FROM user_devices WHERE device_id = ? AND is_active = 1", deviceId);
    }

    private long scheduleVersion(long id) {
        return count("SELECT version FROM schedules WHERE id = ?", id);
    }

    private JsonNode login(String username, String passwordKey) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("username", username, "password", envOrFail(passwordKey)));
        Reply r = post("/auth/login", null, body);
        assertThat(r.status()).isEqualTo(200);
        return r.json();
    }

    private Reply get(String uri, String jwt) throws Exception {
        return send("GET", uri, jwt, null, null);
    }

    private Reply post(String uri, String jwt, String body) throws Exception {
        return send("POST", uri, jwt, JSON, body);
    }

    private Reply patch(long scheduleId, String body) throws Exception {
        return send("PATCH", "/schedules/" + scheduleId, jwtAdmin, JSON, body);
    }

    private Reply createTicket(String key, String body) throws Exception {
        return key == null ? post("/tickets", jwtCd, body)
                : send("POST", "/tickets", jwtCd, JSON, body, "Idempotency-Key", key);
    }

    /** Version 1 WAITING_CD without a due time, the only kind on which T04 takes dueAt. */
    private long alarmTicket() throws Exception {
        Reply r = post("/alarms", jwtCd, alarm("HAN-" + UUID.randomUUID(), "\"MAJOR\""));
        assertThat(r.status()).isEqualTo(201);
        return r.json().path("ticketId").asLong();
    }

    /** T04 on a version 1 work order; {@code more} holds the fields after ftUserId. */
    private Reply assign(long id, String more) throws Exception {
        return post("/tickets/" + id + "/assign", jwtCd, "{\"expectedVersion\":1,\"ftUserId\":" + ftId + more + "}");
    }
    private Reply runNow(long scheduleId, String key) throws Exception {
        String uri = "/schedules/" + scheduleId + "/run-now";
        return key == null ? post(uri, jwtAdmin, "{}")
                : send("POST", uri, jwtAdmin, JSON, "{}", "Idempotency-Key", key);
    }

    private Reply send(String method, String uri, String jwt, String contentType, String body, String... headers)
            throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + uri))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (jwt != null) {
            b.header("Authorization", "Bearer " + jwt);
        }
        if (contentType != null) {
            b.header("Content-Type", contentType);
        }
        if (headers.length > 0) {
            b.headers(headers);
        }
        HttpResponse<String> res = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
        String raw = res.body() == null ? "" : res.body();
        String type = res.headers().firstValue("Content-Type").orElse("");
        return new Reply(res.statusCode(), type, raw,
                type.startsWith(JSON) ? objectMapper.readTree(raw) : objectMapper.createObjectNode());
    }
}
