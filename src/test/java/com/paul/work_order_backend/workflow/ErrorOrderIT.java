package com.paul.work_order_backend.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Error order of docs/wo-be/05-STATE-MACHINE.md section 6 (F01: BE-002):
 * 403, 400, expectedVersion 422, 404, 409 VERSION_CONFLICT, 409 INVALID_STATE, business 422.
 * One work order per state is shared by all cases, because a rejected command must change nothing.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ErrorOrderIT extends BaseIntegrationIT {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String FUTURE = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS).toString();
    private static final String PAST = "2020-01-01T00:00:00Z";
    private static final String DEVICE_NAME = "ErrorOrderIT";
    private static final long MISSING_ID = 999_999_999_999L;

    enum Who { ADMIN, CD, FT_A, FT_B }

    /** Every ticket but WAITING_CD_NO_DUE has a due date and version 2 or more. */
    enum Target { WAITING_CD, WAITING_CD_NO_DUE, WAITING_FT, IN_PROGRESS, PAUSED, PENDING_APPROVAL, SCHEDULE, NOTHING }

    enum Cmd {
        ASSIGN("/assign"), REJECT("/reject"), ACCEPT("/accept"), PAUSE("/pause"), RESUME("/resume"),
        UPLOAD("/evidence-upload-urls"), COMPLETE("/complete"), APPROVE("/approve"), PATCH_SCHEDULE("");

        private final String path;

        Cmd(String path) {
            this.path = path;
        }
    }

    enum Ver { CURRENT, OLD, ABSENT, NULL, ZERO }

    /** {@code rest} holds the body fields after expectedVersion. */
    record Case(String name, Who who, Cmd cmd, Target target, Ver ver, String rest, int status, String code, String field) {
        @Override
        public String toString() {
            return name;
        }
    }

    record Reply(int status, String raw, JsonNode json) {
        List<String> fields() {
            return json.path("fieldErrors").valueStream().map(n -> n.path("field").asString()).toList();
        }
    }

    @Autowired
    private JdbcTemplate jdbc;

    private final Map<Who, String> jwt = new EnumMap<>(Who.class);
    private final Map<Target, Long> ids = new EnumMap<>(Target.class);
    private final Map<Long, Long> pushesAfterSetup = new HashMap<>();
    private final String run = UUID.randomUUID().toString().substring(0, 8);
    private long ftA;
    private long ftB;
    private long cdId;

    @BeforeAll
    void createOneTargetPerState() throws Exception {
        jwt.put(Who.ADMIN, login("admin.demo", "SEED_ADMIN_PASSWORD").path("accessToken").asString());
        JsonNode cd = login("cd.demo", "SEED_CD_PASSWORD");
        JsonNode a = login("ft.a", "SEED_FTA_PASSWORD");
        JsonNode b = login("ft.b", "SEED_FTB_PASSWORD");
        jwt.put(Who.CD, cd.path("accessToken").asString());
        jwt.put(Who.FT_A, a.path("accessToken").asString());
        jwt.put(Who.FT_B, b.path("accessToken").asString());
        cdId = cd.path("user").path("id").asLong();
        ftA = a.path("user").path("id").asLong();
        ftB = b.path("user").path("id").asLong();
        for (Who ft : List.of(Who.FT_A, Who.FT_B)) {
            String device = "order-" + ft + "-" + run;
            ok(send("POST", "/devices", ft, "{\"deviceId\":\"" + device + "\",\"deviceName\":\"" + DEVICE_NAME
                    + "\",\"platform\":\"ANDROID\",\"pushToken\":\"tok-" + device + "\",\"registrationSeq\":1}"), 200);
        }

        ids.put(Target.NOTHING, MISSING_ID);
        ids.put(Target.WAITING_FT, newTicket());
        long rejected = newTicket();
        ok(command(Who.FT_A, Cmd.REJECT, rejected, "{\"expectedVersion\":2,\"reason\":\"Ngoài địa bàn\"}"), 200);
        ids.put(Target.WAITING_CD, rejected);
        ids.put(Target.IN_PROGRESS, acceptedTicket());
        long paused = acceptedTicket();
        ok(command(Who.FT_A, Cmd.PAUSE, paused, "{\"expectedVersion\":3,\"reason\":\"Chờ điện\"}"), 200);
        ids.put(Target.PAUSED, paused);
        long submitted = acceptedTicket();
        ok(command(Who.FT_A, Cmd.COMPLETE, submitted, "{\"expectedVersion\":3,\"description\":\"Xong\"}"), 200);
        ids.put(Target.PENDING_APPROVAL, submitted);
        ids.put(Target.WAITING_CD_NO_DUE, ok(send("POST", "/alarms", Who.CD,
                "{\"sourceSystem\":\"GNOC\",\"externalTicketId\":\"ORD-" + run + "\",\"externalAlarmId\":\"A1\","
                        + "\"alarmCode\":\"X\",\"targetObject\":\"BTS\",\"severity\":\"MAJOR\",\"title\":\"Order\"}"), 201)
                .json().path("ticketId").asLong());
        long schedule = ok(send("POST", "/schedules", Who.ADMIN, "{\"title\":\"Order " + run + "\",\"priority\":\"P3\","
                + "\"ftUserId\":" + ftA + ",\"durationMinutes\":60,\"cronExpr\":\"0 0 3 * * *\",\"isActive\":false}"), 201)
                .json().path("id").asLong();
        ok(send("PATCH", "/schedules/" + schedule, Who.ADMIN, "{\"expectedVersion\":1,\"priority\":\"P2\"}"), 200);
        ids.put(Target.SCHEDULE, schedule);

        for (Target t : List.of(Target.WAITING_CD, Target.WAITING_FT, Target.IN_PROGRESS, Target.PAUSED,
                Target.PENDING_APPROVAL, Target.WAITING_CD_NO_DUE)) {
            long expected = t == Target.WAITING_CD_NO_DUE ? 0 : 1;
            long deadline = System.currentTimeMillis() + 5000;
            while (pushes(ids.get(t)) < expected && System.currentTimeMillis() < deadline) {
                Thread.sleep(50);
            }
            assertThat(pushes(ids.get(t))).as("pushes of " + t).isEqualTo(expected);
            pushesAfterSetup.put(ids.get(t), expected);
        }
    }

    /** Push is sent after commit on another thread, so it is checked once more when every case is done. */
    @AfterAll
    void rejectedCommandsSentNoPush() throws Exception {
        try {
            Thread.sleep(1000);
            pushesAfterSetup.forEach((id, n) -> assertThat(pushes(id)).as("pushes of ticket " + id).isEqualTo(n));
        } finally {
            jdbc.update("UPDATE user_devices SET is_active = 0, push_token = NULL WHERE device_name = ?", DEVICE_NAME);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void errorFollowsTheCommonOrderAndChangesNothing(Case c) throws Exception {
        long id = ids.get(c.target());
        String before = state(c.target(), id);
        long current = c.target() == Target.NOTHING ? 2 : version(c.target(), id);
        String version = switch (c.ver()) {
            case CURRENT -> "\"expectedVersion\":" + current;
            case OLD -> "\"expectedVersion\":" + (current - 1);
            case ABSENT -> "";
            case NULL -> "\"expectedVersion\":null";
            case ZERO -> "\"expectedVersion\":0";
        };
        String rest = c.rest().replace("$A", "" + ftA).replace("$B", "" + ftB).replace("$CD", "" + cdId).replace("$ID", "" + id);
        String body = "{" + version + (version.isEmpty() || rest.isEmpty() ? "" : ",") + rest + "}";

        Reply r = command(c.who(), c.cmd(), id, body);

        SoftAssertions soft = new SoftAssertions();
        soft.assertThat(r.status()).as(c + ": status").isEqualTo(c.status());
        soft.assertThat(r.json().path("code").asString()).as(c + ": code").isEqualTo(c.code());
        soft.assertThat(r.fields()).as(c + ": fields").isEqualTo(c.field() == null ? List.of() : List.of(c.field()));
        JsonNode shown = r.json().path("currentVersion");
        if ("VERSION_CONFLICT".equals(c.code())) {
            soft.assertThat(shown.asLong(-1)).as(c + ": currentVersion").isEqualTo(current);
        } else {
            soft.assertThat(shown.isNull()).as(c + ": currentVersion is null").isTrue();
        }
        soft.assertThat(state(c.target(), id)).as(c + ": state after the rejected command").isEqualTo(before);
        soft.assertAll();
    }

    static Stream<Case> cases() {
        List<Case> out = new ArrayList<>();
        String sixFiles = files(6);
        String sixKeys = "\"imageKeys\":[\"1\",\"2\",\"3\",\"4\",\"5\",\"6\"]";
        String long501 = "\"reason\":\"" + "x".repeat(501) + "\"";

        // 1-4: outside the caller's scope
        notFound(out, "01 T07", Who.FT_B, Cmd.PAUSE, Target.IN_PROGRESS, "\"reason\":\"  \"");
        notFound(out, "02 T05", Who.FT_B, Cmd.REJECT, Target.WAITING_FT, "\"reason\":\"  \"");
        notFound(out, "03 T10", Who.FT_B, Cmd.COMPLETE, Target.IN_PROGRESS, "");
        notFound(out, "03 T10 six images", Who.FT_B, Cmd.COMPLETE, Target.IN_PROGRESS, sixKeys);
        notFound(out, "04 T09", Who.FT_B, Cmd.UPLOAD, Target.IN_PROGRESS, "\"files\":[]");
        // 5-8: wrong state before business data
        invalidState(out, "05 T10 no evidence", Who.FT_A, Cmd.COMPLETE, Target.PAUSED, "");
        invalidState(out, "05 T10 six images", Who.FT_A, Cmd.COMPLETE, Target.PAUSED, sixKeys);
        invalidState(out, "05 T10 long description", Who.FT_A, Cmd.COMPLETE, Target.WAITING_FT,
                "\"description\":\"" + "x".repeat(2001) + "\"");
        invalid(out, "06 T10 six images", Who.FT_A, Cmd.COMPLETE, Target.IN_PROGRESS, sixKeys, "INVALID_IMAGE", "imageKeys");
        invalidState(out, "07 T04 unknown FT", Who.CD, Cmd.ASSIGN, Target.IN_PROGRESS, "\"ftUserId\":" + MISSING_ID);
        invalidState(out, "07 T04 no FT", Who.CD, Cmd.ASSIGN, Target.IN_PROGRESS, "");
        invalidState(out, "08 T11 not_ok without data", Who.CD, Cmd.APPROVE, Target.IN_PROGRESS, "\"decision\":\"not_ok\"");
        invalidState(out, "08 T11 unknown decision", Who.CD, Cmd.APPROVE, Target.IN_PROGRESS, "\"decision\":\"maybe\"");
        invalidState(out, "08 T05 CD blank reason", Who.CD, Cmd.REJECT, Target.IN_PROGRESS, "\"reason\":\" \"");
        invalidState(out, "08 T05 FT blank reason", Who.FT_A, Cmd.REJECT, Target.IN_PROGRESS, "\"reason\":\" \"");
        invalidState(out, "08 T07 blank reason", Who.FT_A, Cmd.PAUSE, Target.PAUSED, "\"reason\":\" \"");
        invalidState(out, "08 T09 no files", Who.FT_A, Cmd.UPLOAD, Target.PAUSED, "\"files\":[]");
        // 9: missing work order
        notFound(out, "09 T11", Who.CD, Cmd.APPROVE, Target.NOTHING, "\"decision\":\"not_ok\"");
        notFound(out, "09 T11 no decision", Who.CD, Cmd.APPROVE, Target.NOTHING, "");
        notFound(out, "09 T04", Who.CD, Cmd.ASSIGN, Target.NOTHING, "\"ftUserId\":0");
        notFound(out, "09 T05", Who.CD, Cmd.REJECT, Target.NOTHING, "");
        notFound(out, "09 T07", Who.FT_A, Cmd.PAUSE, Target.NOTHING, "");
        notFound(out, "09 T09", Who.FT_A, Cmd.UPLOAD, Target.NOTHING, sixFiles);
        notFound(out, "09 T10", Who.FT_A, Cmd.COMPLETE, Target.NOTHING, "");
        // 10-11: schedules
        for (String rest : List.of("", "\"title\":null", "\"title\":\"\"", "\"durationMinutes\":0")) {
            notFound(out, "10 L03 {" + rest + "}", Who.ADMIN, Cmd.PATCH_SCHEDULE, Target.NOTHING, rest);
            stale(out, "11 L03 {" + rest + "}", Who.ADMIN, Cmd.PATCH_SCHEDULE, Target.SCHEDULE, rest);
        }
        // 12: stale version before state and business data
        for (Target t : List.of(Target.WAITING_CD, Target.IN_PROGRESS)) {
            stale(out, "12 T04 " + t, Who.CD, Cmd.ASSIGN, t, "\"ftUserId\":0");
            stale(out, "12 T05 CD " + t, Who.CD, Cmd.REJECT, t, "\"reason\":\"\"");
        }
        stale(out, "12 T05 FT", Who.FT_A, Cmd.REJECT, Target.WAITING_FT, long501);
        for (Target t : List.of(Target.IN_PROGRESS, Target.PAUSED)) {
            stale(out, "12 T07 " + t, Who.FT_A, Cmd.PAUSE, t, "");
            stale(out, "12 T09 " + t, Who.FT_A, Cmd.UPLOAD, t, "\"files\":[null]");
            stale(out, "12 T10 " + t, Who.FT_A, Cmd.COMPLETE, t, "\"description\":\"  \"");
        }
        stale(out, "12 T11 decision", Who.CD, Cmd.APPROVE, Target.PENDING_APPROVAL, "\"decision\":\"maybe\"");
        stale(out, "12 T11 not_ok", Who.CD, Cmd.APPROVE, Target.PENDING_APPROVAL, "\"decision\":\"not_ok\"");
        // 13: no usable version, before 404
        Map<Cmd, Who> seven = new EnumMap<>(Map.of(Cmd.ASSIGN, Who.CD, Cmd.REJECT, Who.CD, Cmd.PAUSE, Who.FT_A,
                Cmd.UPLOAD, Who.FT_A, Cmd.COMPLETE, Who.FT_A, Cmd.APPROVE, Who.CD, Cmd.PATCH_SCHEDULE, Who.ADMIN));
        seven.forEach((cmd, who) -> {
            for (Ver v : List.of(Ver.ABSENT, Ver.NULL, Ver.ZERO)) {
                out.add(new Case("13 " + cmd + " version " + v, who, cmd, Target.NOTHING, v, "",
                        422, "VALIDATION_ERROR", "expectedVersion"));
            }
        });
        // 14: right owner, version and state, wrong business data
        for (String[] ft : new String[][] {{"", "VALIDATION_ERROR"}, {"\"ftUserId\":null", "VALIDATION_ERROR"},
                {"\"ftUserId\":0", "VALIDATION_ERROR"}, {"\"ftUserId\":" + MISSING_ID, "INVALID_FT"}, {"\"ftUserId\":$CD", "INVALID_FT"}}) {
            invalid(out, "14 T04 {" + ft[0] + "}", Who.CD, Cmd.ASSIGN, Target.WAITING_CD, ft[0], ft[1], "ftUserId");
            invalid(out, "14 T11 not_ok {" + ft[0] + "}", Who.CD, Cmd.APPROVE, Target.PENDING_APPROVAL,
                    "\"decision\":\"not_ok\",\"reason\":\"Chụp lại\"" + (ft[0].isEmpty() ? "" : "," + ft[0]), ft[1], "ftUserId");
        }
        invalid(out, "14 T04 due again", Who.CD, Cmd.ASSIGN, Target.WAITING_CD, "\"ftUserId\":$A,\"dueAt\":\"" + FUTURE + "\"",
                "VALIDATION_ERROR", "dueAt");
        invalid(out, "14 T04 no due", Who.CD, Cmd.ASSIGN, Target.WAITING_CD_NO_DUE, "\"ftUserId\":$A", "VALIDATION_ERROR", "dueAt");
        invalid(out, "14 T04 past due", Who.CD, Cmd.ASSIGN, Target.WAITING_CD_NO_DUE,
                "\"ftUserId\":$A,\"dueAt\":\"" + PAST + "\"", "VALIDATION_ERROR", "dueAt");
        for (String reason : List.of("", "\"reason\":null", "\"reason\":\"\"", "\"reason\":\"  \"", long501)) {
            String shown = " {" + reason.substring(0, Math.min(reason.length(), 14)) + "}";
            invalid(out, "14 T05 CD" + shown, Who.CD, Cmd.REJECT, Target.WAITING_CD, reason, "VALIDATION_ERROR", "reason");
            invalid(out, "14 T05 FT" + shown, Who.FT_A, Cmd.REJECT, Target.WAITING_FT, reason, "VALIDATION_ERROR", "reason");
            invalid(out, "14 T07" + shown, Who.FT_A, Cmd.PAUSE, Target.IN_PROGRESS, reason, "VALIDATION_ERROR", "reason");
            invalid(out, "14 T11 not_ok" + shown, Who.CD, Cmd.APPROVE, Target.PENDING_APPROVAL,
                    "\"decision\":\"not_ok\",\"ftUserId\":$B" + (reason.isEmpty() ? "" : "," + reason), "VALIDATION_ERROR", "reason");
        }
        for (String decision : List.of("", "\"decision\":null", "\"decision\":\" \"", "\"decision\":\"OK\"")) {
            invalid(out, "14 T11 {" + decision + "}", Who.CD, Cmd.APPROVE, Target.PENDING_APPROVAL, decision,
                    "VALIDATION_ERROR", "decision");
        }
        for (String files : List.of("", "\"files\":null", "\"files\":[]", sixFiles)) {
            invalid(out, "14 T09 {" + (files.equals(sixFiles) ? "six files" : files) + "}", Who.FT_A, Cmd.UPLOAD,
                    Target.IN_PROGRESS, files, "VALIDATION_ERROR", "files");
        }
        file(out, "null", "VALIDATION_ERROR", "files[0]");
        file(out, "{\"sizeBytes\":10}", "VALIDATION_ERROR", "files[0].contentType");
        file(out, "{\"contentType\":\" \",\"sizeBytes\":10}", "VALIDATION_ERROR", "files[0].contentType");
        file(out, "{\"contentType\":\"image/gif\",\"sizeBytes\":10}", "INVALID_IMAGE", "files");
        file(out, "{\"contentType\":\"image/png\"}", "VALIDATION_ERROR", "files[0].sizeBytes");
        file(out, "{\"contentType\":\"image/png\",\"sizeBytes\":0}", "VALIDATION_ERROR", "files[0].sizeBytes");
        file(out, "{\"contentType\":\"image/png\",\"sizeBytes\":5242881}", "VALIDATION_ERROR", "files[0].sizeBytes");
        for (String none : List.of("", "\"description\":\"  \",\"imageKeys\":[]", "\"description\":null,\"imageKeys\":null")) {
            invalid(out, "14 T10 {" + none + "}", Who.FT_A, Cmd.COMPLETE, Target.IN_PROGRESS, none, "EVIDENCE_REQUIRED", "description");
        }
        invalid(out, "14 T10 long description", Who.FT_A, Cmd.COMPLETE, Target.IN_PROGRESS,
                "\"description\":\"" + "x".repeat(2001) + "\"", "VALIDATION_ERROR", "description");
        String uuid = "/7c81ba22-c8fd-4a2f-b9f8-817a35f98ff9.jpg\"";
        for (String keys : List.of("null", "\"http://x/y.jpg\"", "\"tmp/$ID/1/$B" + uuid, "\"tmp/$ID/1/$A" + uuid,
                "\"tmp/99999999999999999999999/1/$A" + uuid, "\"tmp/$ID/1/$A" + uuid + ",\"tmp/$ID/1/$A" + uuid)) {
            invalid(out, "14 T10 text and keys [" + keys + "]", Who.FT_A, Cmd.COMPLETE, Target.IN_PROGRESS,
                    "\"description\":\"Xong\",\"imageKeys\":[" + keys + "]", "INVALID_IMAGE", "imageKeys");
        }
        for (String[] l03 : new String[][] {{"", "VALIDATION_ERROR", "title"}, {"\"title\":\"\"", "VALIDATION_ERROR", "title"},
                {"\"title\":\"  \"", "VALIDATION_ERROR", "title"}, {"\"title\":\"" + "x".repeat(201) + "\"", "VALIDATION_ERROR", "title"},
                {"\"priority\":null", "VALIDATION_ERROR", "priority"},
                {"\"ftUserId\":0", "VALIDATION_ERROR", "ftUserId"}, {"\"ftUserId\":" + MISSING_ID, "INVALID_FT", "ftUserId"},
                {"\"durationMinutes\":0", "VALIDATION_ERROR", "durationMinutes"},
                {"\"durationMinutes\":525601", "VALIDATION_ERROR", "durationMinutes"},
                {"\"cronExpr\":\"\"", "VALIDATION_ERROR", "cronExpr"},
                {"\"cronExpr\":\"" + "0".repeat(121) + "\"", "VALIDATION_ERROR", "cronExpr"},
                {"\"cronExpr\":\"every day\"", "INVALID_CRON", "cronExpr"}}) {
            invalid(out, "14 L03 {" + l03[0].substring(0, Math.min(l03[0].length(), 30)) + "}", Who.ADMIN, Cmd.PATCH_SCHEDULE,
                    Target.SCHEDULE, l03[0], l03[1], l03[2]);
        }
        // 15: role before body
        for (Object[] r : new Object[][] {{Who.FT_A, Cmd.ASSIGN}, {Who.ADMIN, Cmd.REJECT}, {Who.CD, Cmd.PAUSE}, {Who.CD, Cmd.UPLOAD},
                {Who.ADMIN, Cmd.COMPLETE}, {Who.FT_A, Cmd.APPROVE}, {Who.CD, Cmd.PATCH_SCHEDULE}}) {
            out.add(new Case("15 " + r[1] + " by " + r[0], (Who) r[0], (Cmd) r[1], Target.NOTHING, Ver.ZERO,
                    "\"unknown\":1", 403, "FORBIDDEN", null));
        }
        // T11 ok with extra data is a structure error: before the version check and the lookup
        for (String extra : List.of("\"reason\":\"x\"", "\"ftUserId\":$A")) {
            for (Ver v : List.of(Ver.CURRENT, Ver.OLD, Ver.ABSENT)) {
                out.add(new Case("16 T11 ok with " + extra + ", version " + v, Who.CD, Cmd.APPROVE, Target.PENDING_APPROVAL, v,
                        "\"decision\":\"ok\"," + extra, 400, "BAD_REQUEST", null));
            }
            out.add(new Case("16 T11 ok with " + extra + ", missing WO", Who.CD, Cmd.APPROVE, Target.NOTHING, Ver.CURRENT,
                    "\"decision\":\"ok\"," + extra, 400, "BAD_REQUEST", null));
        }
        return out.stream();
    }

    /** R03 BE-002: the path is read before the body, and the role before both. */
    @Test
    void badPathIdIs400BeforeTheBodyIsChecked() throws Exception {
        Map<Cmd, Who> allowed = new EnumMap<>(Map.of(Cmd.ASSIGN, Who.CD, Cmd.REJECT, Who.CD, Cmd.ACCEPT, Who.FT_A,
                Cmd.PAUSE, Who.FT_A, Cmd.RESUME, Who.FT_A, Cmd.UPLOAD, Who.FT_A, Cmd.COMPLETE, Who.FT_A,
                Cmd.APPROVE, Who.CD, Cmd.PATCH_SCHEDULE, Who.ADMIN));
        assertThat(allowed.keySet()).containsExactlyInAnyOrder(Cmd.values());
        SoftAssertions soft = new SoftAssertions();
        for (Map.Entry<Cmd, Who> e : allowed.entrySet()) {
            Who wrongRole = e.getValue() == Who.FT_A || e.getKey() == Cmd.PATCH_SCHEDULE ? Who.CD : Who.ADMIN;
            for (long id : new long[] {0, -1, 1_000_000_000_000_000L}) {
                for (String body : List.of("{}", "{\"expectedVersion\":null}", "{\"expectedVersion\":0}")) {
                    String what = e.getKey() + " id " + id + " " + body;
                    Reply r = command(e.getValue(), e.getKey(), id, body);
                    soft.assertThat(r.status()).as(what).isEqualTo(400);
                    soft.assertThat(r.json().path("code").asString()).as(what).isEqualTo("BAD_REQUEST");
                    soft.assertThat(r.fields()).as(what).isEmpty();
                }
                soft.assertThat(command(wrongRole, e.getKey(), id, "{}").status()).as(e.getKey() + " wrong role").isEqualTo(403);
            }
        }
        Reply unknownEnum = command(Who.ADMIN, Cmd.PATCH_SCHEDULE, 0, "{\"expectedVersion\":1,\"priority\":\"P9\"}");
        soft.assertThat(unknownEnum.status()).as("L03 unknown enum").isEqualTo(400);
        soft.assertAll();
    }

    /** A foreign work order must be indistinguishable from a missing one. */
    @Test
    void foreignTicketLooksExactlyLikeAMissingOne() throws Exception {
        SoftAssertions soft = new SoftAssertions();
        Map<Cmd, String> bodies = new EnumMap<>(Map.of(
                Cmd.REJECT, "{\"expectedVersion\":2,\"reason\":\"x\"}", Cmd.ACCEPT, "{\"expectedVersion\":2}",
                Cmd.PAUSE, "{\"expectedVersion\":3,\"reason\":\"x\"}", Cmd.RESUME, "{\"expectedVersion\":3}",
                Cmd.UPLOAD, "{\"expectedVersion\":3," + files(1) + "}", Cmd.COMPLETE, "{\"expectedVersion\":3,\"description\":\"x\"}"));
        for (Map.Entry<Cmd, String> e : bodies.entrySet()) {
            Reply foreign = command(Who.FT_B, e.getKey(), ids.get(Target.IN_PROGRESS), e.getValue());
            Reply missing = command(Who.FT_B, e.getKey(), MISSING_ID, e.getValue());
            soft.assertThat(foreign.status()).as(e.getKey() + "").isEqualTo(404);
            soft.assertThat(withoutTrace(foreign)).as(e.getKey() + "").isEqualTo(withoutTrace(missing));
        }
        Reply foreign = send("GET", "/tickets/" + ids.get(Target.IN_PROGRESS), Who.FT_B, null);
        Reply missing = send("GET", "/tickets/" + MISSING_ID, Who.FT_B, null);
        soft.assertThat(foreign.status()).as("T03").isEqualTo(404);
        soft.assertThat(withoutTrace(foreign)).as("T03").isEqualTo(withoutTrace(missing));
        soft.assertAll();
    }

    /** Control: moving the checks must not tighten or loosen the limits. */
    @Test
    void valuesAtTheLimitsAreAccepted() throws Exception {
        long id = acceptedTicket();
        ok(command(Who.FT_A, Cmd.PAUSE, id, "{\"expectedVersion\":3,\"reason\":\"" + "x".repeat(500) + "\"}"), 200);
        ok(command(Who.FT_A, Cmd.RESUME, id, "{\"expectedVersion\":4}"), 200);
        ok(command(Who.FT_A, Cmd.UPLOAD, id, "{\"expectedVersion\":5," + files(5).replace(":10}", ":5242880}") + "}"), 200);
        ok(command(Who.FT_A, Cmd.COMPLETE, id, "{\"expectedVersion\":5,\"description\":\"" + "x".repeat(2000) + "\"}"), 200);
        ok(command(Who.CD, Cmd.APPROVE, id, "{\"expectedVersion\":6,\"decision\":\"not_ok\",\"reason\":\"x\",\"ftUserId\":" + ftB + "}"), 200);
    }

    /** Control: Swagger must keep showing the limits now that they are checked in the services. */
    @Test
    void runtimeSchemaStillShowsTheContractLimits() throws Exception {
        JsonNode contract = YAMLMapper.builder().build().readTree(Path.of("contracts/openapi.yaml").toFile());
        JsonNode runtime = send("GET", "/v3/api-docs", null, null).json();
        SoftAssertions soft = new SoftAssertions();
        for (String name : List.of("ReasonRequest", "AssignRequest", "UploadRequest", "UploadFileSpec", "CompleteRequest",
                "PatchScheduleRequest")) {
            soft.assertThat(limits(runtime, name)).as(name).isEqualTo(limits(contract, name));
        }
        soft.assertAll();
    }

    private static Map<String, String> limits(JsonNode doc, String schemaName) {
        JsonNode schema = doc.path("components").path("schemas").path(schemaName);
        Map<String, String> m = new TreeMap<>();
        schema.path("required").forEach(n -> m.put(n.asString() + ".required", "true"));
        schema.path("properties").properties().forEach(p -> {
            for (String k : List.of("minLength", "maxLength", "minItems", "maxItems", "minimum", "maximum")) {
                if (p.getValue().has(k)) {
                    m.put(p.getKey() + "." + k, p.getValue().path(k).asString());
                }
            }
        });
        return m;
    }

    // ---------------------------------------------------------------- table helpers

    private static void notFound(List<Case> out, String name, Who who, Cmd cmd, Target t, String rest) {
        out.add(new Case(name + " -> 404", who, cmd, t, Ver.CURRENT, rest, 404, "NOT_FOUND", null));
    }

    private static void invalidState(List<Case> out, String name, Who who, Cmd cmd, Target t, String rest) {
        out.add(new Case(name + " -> INVALID_STATE", who, cmd, t, Ver.CURRENT, rest, 409, "INVALID_STATE", null));
    }

    private static void stale(List<Case> out, String name, Who who, Cmd cmd, Target t, String rest) {
        out.add(new Case(name + " -> VERSION_CONFLICT", who, cmd, t, Ver.OLD, rest, 409, "VERSION_CONFLICT", null));
    }

    private static void invalid(List<Case> out, String name, Who who, Cmd cmd, Target t, String rest, String code, String field) {
        out.add(new Case(name + " -> " + code, who, cmd, t, Ver.CURRENT, rest, 422, code, field));
    }

    private static void file(List<Case> out, String file, String code, String field) {
        invalid(out, "14 T09 file " + file, Who.FT_A, Cmd.UPLOAD, Target.IN_PROGRESS, "\"files\":[" + file + "]", code, field);
    }

    private static String files(int n) {
        String[] all = new String[n];
        Arrays.fill(all, "{\"contentType\":\"image/jpeg\",\"sizeBytes\":10}");
        return "\"files\":[" + String.join(",", all) + "]";
    }

    // ---------------------------------------------------------------- HTTP and database helpers

    private long newTicket() throws Exception {
        Reply r = send("POST", "/tickets", Who.CD, "{\"title\":\"Order " + run + "\",\"priority\":\"P2\",\"dueAt\":\"" + FUTURE
                + "\",\"ftUserId\":" + ftA + "}", "Idempotency-Key", UUID.randomUUID().toString());
        return ok(r, 201).json().path("ticketId").asLong();
    }

    private long acceptedTicket() throws Exception {
        long id = newTicket();
        ok(command(Who.FT_A, Cmd.ACCEPT, id, "{\"expectedVersion\":2}"), 200);
        return id;
    }

    private long pushes(long ticketId) {
        return recordingGateway().snapshot().stream().filter(r -> Long.valueOf(ticketId).equals(r.ticketId())).count();
    }

    private long version(Target t, long id) {
        return jdbc.queryForObject("SELECT version FROM " + (t == Target.SCHEDULE ? "schedules" : "work_orders")
                + " WHERE id = ?", Long.class, id);
    }

    private String state(Target t, long id) {
        if (t == Target.NOTHING) {
            return "";
        }
        if (t == Target.SCHEDULE) {
            return jdbc.queryForList("SELECT * FROM schedules WHERE id = ?", id).stream()
                    .map(row -> row.get("VERSION") + "|" + row.get("TITLE") + "|" + row.get("PRIORITY") + "|" + row.get("FT_USER_ID")
                            + "|" + row.get("DURATION_MINUTES") + "|" + row.get("CRON_EXPR") + "|" + row.get("IS_ACTIVE"))
                    .toList().toString();
        }
        return jdbc.queryForObject("SELECT w.version || '|' || w.status || '|' || w.assignment_no || '|' || w.ft_user_id || '|'"
                + " || w.cd_user_id || '|' || TO_CHAR(w.due_at) || '|' || (SELECT COUNT(*) FROM wo_events e WHERE e.ticket_id = w.id)"
                + " || '|' || (SELECT COUNT(*) FROM wo_evidences v WHERE v.ticket_id = w.id)"
                + " FROM work_orders w WHERE w.id = ?", String.class, id) + "|" + pushes(id);
    }

    private JsonNode login(String username, String passwordKey) throws Exception {
        return ok(send("POST", "/auth/login", null, objectMapper.writeValueAsString(
                Map.of("username", username, "password", envOrFail(passwordKey)))), 200).json();
    }

    private static Reply ok(Reply r, int status) {
        assertThat(r.status()).as(r.json().path("code").asString()).isEqualTo(status);
        return r;
    }

    private static Map<String, String> withoutTrace(Reply r) {
        Map<String, String> m = new HashMap<>();
        r.json().properties().forEach(e -> m.put(e.getKey(), e.getValue().toString()));
        m.remove("traceId");
        return m;
    }

    private Reply command(Who who, Cmd cmd, long id, String body) throws Exception {
        return cmd == Cmd.PATCH_SCHEDULE
                ? send("PATCH", "/schedules/" + id, who, body)
                : send("POST", "/tickets/" + id + cmd.path, who, body);
    }

    private Reply send(String method, String uri, Who who, String body, String... headers) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + uri))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/json");
        if (who != null) {
            b.header("Authorization", "Bearer " + jwt.get(who));
        }
        if (headers.length > 0) {
            b.headers(headers);
        }
        HttpResponse<String> res = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(res.statusCode(), res.body(), objectMapper.readTree(res.body()));
    }
}
