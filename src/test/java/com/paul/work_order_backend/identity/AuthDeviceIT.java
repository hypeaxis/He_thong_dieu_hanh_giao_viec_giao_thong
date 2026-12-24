package com.paul.work_order_backend.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.JsonNode;

class AuthDeviceIT extends BaseIntegrationIT {

    private String loginToken(String username, String password) throws Exception {
        ResponseEntity<String> res = restClient.post()
                .uri("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", username, "password", password))
                .retrieve()
                .toEntity(String.class);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        JsonNode json = objectMapper.readTree(res.getBody());
        return json.path("accessToken").asString();
    }

    private JsonNode loginBody(String username, String password) throws Exception {
        ResponseEntity<String> res = restClient.post()
                .uri("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", username, "password", password))
                .retrieve()
                .toEntity(String.class);
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        return objectMapper.readTree(res.getBody());
    }

    @Test
    void q03_q04_q24_q32_authUsersDevicesAndMockTestPush() throws Exception {
        recordingGateway().clear();
        String adminJwt = loginToken("admin.demo", envOrFail("SEED_ADMIN_PASSWORD"));
        String cdJwt = loginToken("cd.demo", envOrFail("SEED_CD_PASSWORD"));
        String ftAJwt = loginToken("ft.a", envOrFail("SEED_FTA_PASSWORD"));
        String ftBJwt = loginToken("ft.b", envOrFail("SEED_FTB_PASSWORD"));
        assertThat(adminJwt).isNotBlank();
        assertThat(cdJwt).isNotBlank();
        assertThat(ftAJwt).isNotBlank();
        assertThat(ftBJwt).isNotBlank();

        // Wrong password -> 401
        try {
            restClient.post().uri("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", "ft.a", "password", "WrongPassword123!"))
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 401");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(401);
            assertThat(objectMapper.readTree(ex.getResponseBodyAsString()).path("code").asString())
                    .isEqualTo("UNAUTHENTICATED");
        }

        // Missing JWT -> 401
        try {
            restClient.get().uri("/users").retrieve().toEntity(String.class);
            throw new AssertionError("Expected 401");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(401);
        }

        // CD calling A04 -> 403
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String newUser = "ft.c." + suffix;
        try {
            restClient.post().uri("/users")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + cdJwt)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", newUser, "fullName", "FT C", "role", "FT", "password", "FtCPassword2026!"))
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 403");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(403);
        }

        // ADMIN creates FT C -> 201, duplicate -> 409
        ResponseEntity<String> createRes = restClient.post().uri("/users")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", newUser, "fullName", "FT C", "phone", "0901234567", "role", "FT", "password", "FtCPassword2026!"))
                .retrieve().toEntity(String.class);
        assertThat(createRes.getStatusCode().value()).isEqualTo(201);
        JsonNode createdUser = objectMapper.readTree(createRes.getBody());
        long ftCId = createdUser.path("id").asLong();
        assertThat(createdUser.has("passwordHash")).isFalse();

        try {
            restClient.post().uri("/users")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", newUser, "fullName", "FT C", "role", "FT", "password", "FtCPassword2026!"))
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 409");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(409);
            assertThat(objectMapper.readTree(ex.getResponseBodyAsString()).path("code").asString())
                    .isEqualTo("USERNAME_TAKEN");
        }

        // CD A03 masks phone and only lists active FT
        ResponseEntity<String> cdUsers = restClient.get().uri("/users?page=0&size=50")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + cdJwt)
                .retrieve().toEntity(String.class);
        assertThat(cdUsers.getStatusCode().value()).isEqualTo(200);
        for (JsonNode item : objectMapper.readTree(cdUsers.getBody()).path("items")) {
            assertThat(item.path("role").asString()).isEqualTo("FT");
            assertThat(item.path("phone").isNull()).isTrue();
        }

        // FT C logs in & registers device with registrationSeq
        String ftCJwt = loginToken(newUser, "FtCPassword2026!");
        String devId = "install-c-" + suffix;
        ResponseEntity<String> regRes = restClient.post().uri("/devices")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + ftCJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "deviceId", devId,
                        "deviceName", "May C",
                        "platform", "ANDROID",
                        "pushToken", "mock-c-" + suffix,
                        "registrationSeq", 1
                ))
                .retrieve().toEntity(String.class);
        assertThat(regRes.getStatusCode().value()).isEqualTo(200);
        JsonNode regJson = objectMapper.readTree(regRes.getBody());
        long deviceRowId = regJson.path("id").asLong();
        assertThat(regJson.path("bindingId").asString()).isNotBlank();
        assertThat(regJson.has("pushToken")).isFalse();
        assertThat(regJson.has("registrationSeq")).isFalse();

        // A06 lists device without bindingId or token
        ResponseEntity<String> listDev = restClient.get().uri("/users/" + ftCId + "/devices")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                .retrieve().toEntity(String.class);
        assertThat(listDev.getStatusCode().value()).isEqualTo(200);
        JsonNode devItem = objectMapper.readTree(listDev.getBody()).path("items").get(0);
        assertThat(devItem.path("id").asLong()).isEqualTo(deviceRowId);
        assertThat(devItem.has("bindingId")).isFalse();
        assertThat(devItem.has("pushToken")).isFalse();

        // A08 test-push -> 202 RECORDED
        ResponseEntity<String> pushRes = restClient.post().uri("/devices/" + deviceRowId + "/test-push")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{}")
                .retrieve().toEntity(String.class);
        assertThat(pushRes.getStatusCode().value()).isEqualTo(202);
        JsonNode pushJson = objectMapper.readTree(pushRes.getBody());
        assertThat(pushJson.path("mode").asString()).isEqualTo("MOCK");
        assertThat(pushJson.path("result").asString()).isEqualTo("RECORDED");

        // A07 remove -> 204, then A08 -> 409 DEVICE_UNAVAILABLE
        ResponseEntity<Void> delRes = restClient.delete().uri("/devices/" + deviceRowId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                .retrieve().toBodilessEntity();
        assertThat(delRes.getStatusCode().value()).isEqualTo(204);

        try {
            restClient.post().uri("/devices/" + deviceRowId + "/test-push")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{}")
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 409");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(409);
            assertThat(objectMapper.readTree(ex.getResponseBodyAsString()).path("code").asString())
                    .isEqualTo("DEVICE_UNAVAILABLE");
        }

        // Unknown property -> 400 BAD_REQUEST
        try {
            restClient.post().uri("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"username\":\"ft.a\",\"password\":\"abc\",\"extraField\":1}")
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 400");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(400);
        }
    }

    @Test
    void q05_deviceRegistrationSeqOrderingAndBindingIdLogout() throws Exception {
        String adminJwt = loginToken("admin.demo", envOrFail("SEED_ADMIN_PASSWORD"));
        JsonNode loginA = loginBody("ft.a", envOrFail("SEED_FTA_PASSWORD"));
        JsonNode loginB = loginBody("ft.b", envOrFail("SEED_FTB_PASSWORD"));
        String jwtA = loginA.path("accessToken").asString();
        String jwtB = loginB.path("accessToken").asString();
        long idB = loginB.path("user").path("id").asLong();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String deviceX = "install-x-" + suffix;

        // Invalid registrationSeq: 0 -> 422, string "12" -> 400
        try {
            restClient.post().uri("/devices")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"deviceId\":\"" + deviceX + "\",\"deviceName\":\"X\",\"platform\":\"ANDROID\",\"pushToken\":\"tok\",\"registrationSeq\":0}")
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 422");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(422);
        }

        try {
            restClient.post().uri("/devices")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"deviceId\":\"" + deviceX + "\",\"deviceName\":\"X\",\"platform\":\"ANDROID\",\"pushToken\":\"tok\",\"registrationSeq\":\"12\"}")
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 400");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(400);
        }

        // A registers seq 10
        JsonNode reg10 = objectMapper.readTree(restClient.post().uri("/devices")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("deviceId", deviceX, "deviceName", "May X", "platform", "ANDROID",
                        "pushToken", "mock-x-" + suffix, "registrationSeq", 10))
                .retrieve().body(String.class));
        String binding10 = reg10.path("bindingId").asString();

        // B registers seq 12 first
        JsonNode reg12 = objectMapper.readTree(restClient.post().uri("/devices")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("deviceId", deviceX, "deviceName", "May X", "platform", "ANDROID",
                        "pushToken", "mock-x-" + suffix, "registrationSeq", 12))
                .retrieve().body(String.class));
        String binding12 = reg12.path("bindingId").asString();
        assertThat(binding12).isNotEqualTo(binding10);

        // Late A seq 11 -> 409 STALE_DEVICE_REGISTRATION, currentVersion null
        try {
            restClient.post().uri("/devices")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("deviceId", deviceX, "deviceName", "May X", "platform", "ANDROID",
                            "pushToken", "mock-x-stale-" + suffix, "registrationSeq", 11))
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 409");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(409);
            JsonNode err = objectMapper.readTree(ex.getResponseBodyAsString());
            assertThat(err.path("code").asString()).isEqualTo("STALE_DEVICE_REGISTRATION");
            assertThat(err.path("currentVersion").isNull()).isTrue();
        }

        // Late A02 logout with stale binding10 -> 204, does NOT revoke B's binding12
        ResponseEntity<Void> logoutRes = restClient.post().uri("/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("deviceId", deviceX, "bindingId", binding10))
                .retrieve().toBodilessEntity();
        assertThat(logoutRes.getStatusCode().value()).isEqualTo(204);

        // Verify B still owns active device X via A06
        boolean bStillActive = false;
        long rowX = -1;
        for (JsonNode d : allDevices(idB, adminJwt)) {
            if (deviceX.equals(d.path("deviceId").asString())) {
                bStillActive = d.path("isActive").asBoolean() && d.path("hasPushToken").asBoolean();
                rowX = d.path("id").asLong();
            }
        }
        assertThat(bStillActive).isTrue();

        // Concurrent race: seq 13 (A) vs seq 14 (B) -> final owner MUST be B
        String deviceRace = "install-race-" + suffix;
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                try {
                    return restClient.post().uri("/devices")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("deviceId", deviceRace, "deviceName", "Race", "platform", "ANDROID",
                                    "pushToken", "mock-race-" + suffix, "registrationSeq", 13))
                            .retrieve().toBodilessEntity().getStatusCode().value();
                } catch (HttpClientErrorException ex) {
                    return ex.getStatusCode().value();
                }
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                try {
                    return restClient.post().uri("/devices")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(Map.of("deviceId", deviceRace, "deviceName", "Race", "platform", "ANDROID",
                                    "pushToken", "mock-race-" + suffix, "registrationSeq", 14))
                            .retrieve().toBodilessEntity().getStatusCode().value();
                } catch (HttpClientErrorException ex) {
                    return ex.getStatusCode().value();
                }
            });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            int s1 = f1.get(10, TimeUnit.SECONDS);
            int s2 = f2.get(10, TimeUnit.SECONDS);
            assertThat(s2).isEqualTo(200);
            assertThat(s1).isIn(200, 409);
        } finally {
            pool.shutdownNow();
        }

        // Cleanup test devices X and Race
        if (rowX > 0) {
            restClient.delete().uri("/devices/" + rowX)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                    .retrieve().toBodilessEntity();
        }
        for (JsonNode d : allDevices(idB, adminJwt)) {
            if (deviceRace.equals(d.path("deviceId").asString())) {
                restClient.delete().uri("/devices/" + d.path("id").asLong())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                        .retrieve().toBodilessEntity();
            }
        }
    }

    /** Every page of A06: ft.b keeps the phones of all earlier runs, so the newest one may be past the first page. */
    private List<JsonNode> allDevices(long userId, String adminJwt) {
        List<JsonNode> all = new ArrayList<>();
        for (int page = 0; ; page++) {
            JsonNode body = objectMapper.readTree(restClient.get().uri("/users/" + userId + "/devices?page=" + page + "&size=50")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminJwt)
                    .retrieve().body(String.class));
            body.path("items").forEach(all::add);
            if (body.path("items").isEmpty()) {
                return all;
            }
        }
    }
}
