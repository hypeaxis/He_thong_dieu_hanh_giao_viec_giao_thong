package com.paul.work_order_backend.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.paul.work_order_backend.support.BaseIntegrationIT;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/** Q32: refused sessions, extra attributes and malformed IDs. {@code Reply.fails} also checks that nothing internal leaks. */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AccessErrorsIT extends BaseIntegrationIT {

    private WoApi api;

    @BeforeAll
    void open(@Autowired ApplicationContext app) {
        api = new WoApi(port, app);
    }

    @AfterAll
    void removePeople() {
        api.close();
    }

    @Test
    void q32_expiredForeignAndForgedTokensAre401() throws Exception {
        byte[] secret = Base64.getDecoder().decode(envOrFail("JWT_SECRET_BASE64").trim());
        byte[] otherSecret = new byte[secret.length];
        new SecureRandom().nextBytes(otherSecret);
        Instant now = Instant.now();
        Instant later = now.plusSeconds(3600);
        String good = sign(claims("wo-backend", "wo-api", later), secret);
        api.send("GET", "/tickets", new Actor(0, "", good), null).ok(200);

        Map<String, String> bad = new LinkedHashMap<>();
        bad.put("expired", sign(claims("wo-backend", "wo-api", now.minusSeconds(5)), secret));
        bad.put("other issuer", sign(claims("someone-else", "wo-api", later), secret));
        bad.put("other audience", sign(claims("wo-backend", "other-api", later), secret));
        bad.put("other signature", sign(claims("wo-backend", "wo-api", later), otherSecret));
        bad.put("no signature", new PlainJWT(claims("wo-backend", "wo-api", later)).serialize());
        bad.put("changed payload", swapPayload(good, sign(claims("wo-backend", "wo-api", later.plusSeconds(60)), otherSecret)));
        bad.put("not a token", "abc");
        for (Map.Entry<String, String> token : bad.entrySet()) {
            Actor intruder = new Actor(0, token.getKey(), token.getValue());
            api.send("GET", "/tickets", intruder, null).fails(401, "UNAUTHENTICATED");
            api.send("POST", "/tickets", intruder, "{}").fails(401, "UNAUTHENTICATED");
        }
        api.send("GET", "/tickets", null, null).fails(401, "UNAUTHENTICATED");
    }

    @Test
    void q32_disabledUserLosesTheRunningSession() throws Exception {
        Actor ft = api.newFt("off");
        long id = api.newTicket(ft);
        api.detail(ft, id).ok(200);
        assertThat(api.jdbc.update("UPDATE app_users SET is_active = 0 WHERE id = ?", ft.id())).isEqualTo(1);
        String before = api.state(id);
        api.detail(ft, id).fails(401, "UNAUTHENTICATED");
        api.command(ft, id, "accept", 2, "").fails(401, "UNAUTHENTICATED");
        api.tryLoginFt(ft.username()).fails(401, "UNAUTHENTICATED");
        assertThat(api.state(id)).isEqualTo(before);
        assertThat(api.jdbc.update("UPDATE app_users SET is_active = 1 WHERE id = ?", ft.id())).isEqualTo(1);
        api.detail(ft, id).ok(200);
    }

    @Test
    void q32_extraAttributeIs400OnEveryRequestWithABody() throws Exception {
        Actor admin = api.admin();
        Actor cd = api.cd();
        Actor ft = api.newFt("extra");
        long id = api.acceptedTicket(ft);
        String before = api.state(id);
        String t = "/tickets/" + id;
        String title = "Extra-" + api.run;
        String due = "\"dueAt\":\"" + WoApi.inHours(1) + "\"";
        extra("POST", "/auth/login", null, "\"username\":\"ft.a\",\"password\":\"x\"");
        extra("POST", "/auth/logout", ft, "");
        extra("POST", "/users", admin, "\"username\":\"extra." + api.run + "\",\"fullName\":\"X\",\"role\":\"FT\",\"password\":\"Extra-Password-1\"");
        extra("POST", "/devices", ft, "\"deviceId\":\"" + api.device("extra") + "\",\"deviceName\":\"X\",\"platform\":\"ANDROID\","
                + "\"pushToken\":null,\"registrationSeq\":1");
        extra("POST", "/devices/999999999999999/test-push", admin, "");
        extra("POST", "/tickets", cd, "\"title\":\"" + title + "\",\"priority\":\"P2\"," + due);
        extra("POST", t + "/assign", cd, "\"expectedVersion\":3,\"ftUserId\":" + ft.id());
        extra("POST", t + "/reject", cd, "\"expectedVersion\":3,\"reason\":\"x\"");
        extra("POST", t + "/accept", ft, "\"expectedVersion\":3");
        extra("POST", t + "/pause", ft, "\"expectedVersion\":3,\"reason\":\"x\"");
        extra("POST", t + "/resume", ft, "\"expectedVersion\":3");
        extra("POST", t + "/evidence-upload-urls", ft, "\"expectedVersion\":3,\"files\":[" + WoApi.file("image/jpeg", 10) + "]");
        extra("POST", t + "/complete", ft, "\"expectedVersion\":3,\"description\":\"Xong\"");
        extra("POST", t + "/approve", cd, "\"expectedVersion\":3,\"decision\":\"ok\"");
        extra("POST", "/alarms", cd, "\"sourceSystem\":\"GNOC\",\"externalTicketId\":\"" + title + "\",\"externalAlarmId\":\"A\","
                + "\"alarmCode\":\"X\",\"targetObject\":\"B\",\"severity\":\"MAJOR\",\"title\":\"" + title + "\"");
        extra("POST", "/schedules", admin, "\"title\":\"" + title + "\",\"priority\":\"P3\",\"ftUserId\":" + ft.id()
                + ",\"durationMinutes\":60,\"cronExpr\":\"0 0 3 * * *\",\"isActive\":false");
        extra("PATCH", "/schedules/999999999999999", admin, "\"expectedVersion\":1,\"title\":\"" + title + "\"");
        extra("POST", "/schedules/999999999999999/run-now", admin, "");
        assertThat(api.state(id)).isEqualTo(before);
        assertThat(api.count("SELECT (SELECT COUNT(*) FROM work_orders WHERE title = ?) + (SELECT COUNT(*) FROM schedules WHERE title = ?)"
                + " + (SELECT COUNT(*) FROM app_users WHERE username = ?) + (SELECT COUNT(*) FROM user_devices WHERE device_id = ?) FROM dual",
                title, title, "extra." + api.run, api.device("extra"))).as("rows written").isZero();
    }

    private void extra(String method, String uri, Actor who, String valid) throws Exception {
        api.send(method, uri, who, "{" + valid + (valid.isEmpty() ? "" : ",") + "\"isAdmin\":true}", "Idempotency-Key",
                UUID.randomUUID().toString()).fails(400, "BAD_REQUEST");
    }

    @Test
    void q32_malformedIdIs400OnEveryPathWithAnId() throws Exception {
        Actor admin = api.admin();
        Actor cd = api.cd();
        Actor ft = api.newFt("ids");
        String v = "{\"expectedVersion\":1}";
        for (String bad : List.of("0", "-1", "abc", "1.5", "1000000000000000", "99999999999999999999999")) {
            badId("GET", "/tickets/" + bad, cd, null);
            badId("GET", "/tickets/" + bad, ft, null);
            badId("POST", "/tickets/" + bad + "/assign", cd, "{\"expectedVersion\":1,\"ftUserId\":" + ft.id() + "}");
            badId("POST", "/tickets/" + bad + "/reject", cd, "{\"expectedVersion\":1,\"reason\":\"x\"}");
            badId("POST", "/tickets/" + bad + "/accept", ft, v);
            badId("POST", "/tickets/" + bad + "/pause", ft, "{\"expectedVersion\":1,\"reason\":\"x\"}");
            badId("POST", "/tickets/" + bad + "/resume", ft, v);
            badId("POST", "/tickets/" + bad + "/evidence-upload-urls", ft,
                    "{\"expectedVersion\":1,\"files\":[" + WoApi.file("image/jpeg", 10) + "]}");
            badId("POST", "/tickets/" + bad + "/complete", ft, "{\"expectedVersion\":1,\"description\":\"x\"}");
            badId("POST", "/tickets/" + bad + "/approve", cd, "{\"expectedVersion\":1,\"decision\":\"ok\"}");
            badId("GET", "/users/" + bad + "/devices", admin, null);
            badId("GET", "/users/" + bad + "/history?from=2026-01-01&to=2026-01-02", cd, null);
            badId("DELETE", "/devices/" + bad, admin, null);
            badId("POST", "/devices/" + bad + "/test-push", admin, "{}");
            badId("PATCH", "/schedules/" + bad, admin, "{\"expectedVersion\":1,\"priority\":\"P2\"}");
            badId("POST", "/schedules/" + bad + "/run-now", admin, "{}");
        }
        api.detail(cd, 999_999_999_999_999L).fails(404, "NOT_FOUND");
    }

    private void badId(String method, String uri, Actor who, String body) throws Exception {
        assertThat(api.send(method, uri, who, body, "Idempotency-Key", UUID.randomUUID().toString()).fails(400, "BAD_REQUEST").status())
                .as(method + " " + uri).isEqualTo(400);
    }

    private JWTClaimsSet claims(String issuer, String audience, Instant expiresAt) throws Exception {
        return new JWTClaimsSet.Builder().subject("" + api.cd().id()).claim("role", "CD").issuer(issuer).audience(audience)
                .issueTime(Date.from(Instant.now().minusSeconds(60))).expirationTime(Date.from(expiresAt))
                .jwtID(UUID.randomUUID().toString()).build();
    }

    private static String sign(JWTClaimsSet claims, byte[] secret) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(secret));
        return jwt.serialize();
    }

    private static String swapPayload(String token, String other) {
        String[] parts = token.split("\\.");
        return parts[0] + "." + other.split("\\.")[1] + "." + parts[2];
    }
}
