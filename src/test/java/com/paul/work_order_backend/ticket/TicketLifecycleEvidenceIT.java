package com.paul.work_order_backend.ticket;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.integration.push.PushDeliveryRecord;
import com.paul.work_order_backend.integration.push.PushType;
import com.paul.work_order_backend.support.BaseIntegrationIT;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

class TicketLifecycleEvidenceIT extends BaseIntegrationIT {

    private JsonNode login(String username, String password) throws Exception {
        String body = restClient.post().uri("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", username, "password", password))
                .retrieve().body(String.class);
        return objectMapper.readTree(body);
    }

    private byte[] createJpeg(int width, int height) throws Exception {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", baos);
        return baos.toByteArray();
    }

    private void putPresigned(String putUrl, byte[] bytes, String contentType) {
        ResponseEntity<Void> res = RestClient.create().put()
                .uri(URI.create(putUrl))
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .body(bytes)
                .retrieve().toBodilessEntity();
        assertThat(res.getStatusCode().is2xxSuccessful()).isTrue();
    }

    private byte[] getPresigned(String getUrl) {
        return RestClient.create().get()
                .uri(URI.create(getUrl))
                .retrieve().body(byte[].class);
    }

    private void waitForPushCount(long ticketId, int expectedMin) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            long count = recordingGateway().snapshot().stream()
                    .filter(r -> Long.valueOf(ticketId).equals(r.ticketId()))
                    .count();
            if (count >= expectedMin) {
                return;
            }
            Thread.sleep(50);
        }
    }

    @Test
    void q06_q08_q09_q10_q11_q13_q19_q25_q28_q30_fullLifecycleWithRealMinio() throws Exception {
        recordingGateway().clear();
        String runId = "IT-" + UUID.randomUUID().toString().substring(0, 8);

        JsonNode admin = login("admin.demo", envOrFail("SEED_ADMIN_PASSWORD"));
        JsonNode cd = login("cd.demo", envOrFail("SEED_CD_PASSWORD"));
        JsonNode ftA = login("ft.a", envOrFail("SEED_FTA_PASSWORD"));
        JsonNode ftB = login("ft.b", envOrFail("SEED_FTB_PASSWORD"));

        String jwtAdmin = admin.path("accessToken").asString();
        String jwtCd = cd.path("accessToken").asString();
        String jwtA = ftA.path("accessToken").asString();
        String jwtB = ftB.path("accessToken").asString();
        long idA = ftA.path("user").path("id").asLong();
        long idB = ftB.path("user").path("id").asLong();

        // Register 1 clean device for A and 1 for B
        JsonNode devA = objectMapper.readTree(restClient.post().uri("/devices")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("deviceId", "dev-a-" + runId, "deviceName", "A", "platform", "ANDROID",
                        "pushToken", "tok-a-" + runId, "registrationSeq", 1))
                .retrieve().body(String.class));
        JsonNode devB = objectMapper.readTree(restClient.post().uri("/devices")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("deviceId", "dev-b-" + runId, "deviceName", "B", "platform", "ANDROID",
                        "pushToken", "tok-b-" + runId, "registrationSeq", 1))
                .retrieve().body(String.class));
        long rowA = devA.path("id").asLong();
        long rowB = devB.path("id").asLong();

        try {
            // === Q06: T01 past dueAt -> 422, valid create with FT -> 201 v2, replay -> 200, reused key -> 409 ===
            String futureDue = OffsetDateTime.now(ZoneOffset.UTC).plusHours(2).toString();
            String pastDue = OffsetDateTime.now(ZoneOffset.UTC).minusHours(1).toString();

            try {
                restClient.post().uri("/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("title", "Past", "priority", "P2", "dueAt", pastDue))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 422 for past dueAt");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(422);
            }

            String manualKey = UUID.randomUUID().toString();
            ResponseEntity<String> t01First = restClient.post().uri("/tickets")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .header("Idempotency-Key", manualKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("title", "Manual " + runId, "priority", "P2", "dueAt", futureDue, "ftUserId", idA))
                    .retrieve().toEntity(String.class);
            assertThat(t01First.getStatusCode().value()).isEqualTo(201);
            JsonNode manualWo = objectMapper.readTree(t01First.getBody());
            assertThat(manualWo.path("version").asLong()).isEqualTo(2L);
            assertThat(manualWo.path("status").asString()).isEqualTo("WAITING_FT");

            ResponseEntity<String> t01Replay = restClient.post().uri("/tickets")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .header("Idempotency-Key", manualKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("title", "Manual " + runId, "priority", "P2", "dueAt", futureDue, "ftUserId", idA))
                    .retrieve().toEntity(String.class);
            assertThat(t01Replay.getStatusCode().value()).isEqualTo(200);
            assertThat(objectMapper.readTree(t01Replay.getBody()).path("ticketId").asLong())
                    .isEqualTo(manualWo.path("ticketId").asLong());

            try {
                restClient.post().uri("/tickets")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                        .header("Idempotency-Key", manualKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("title", "Different " + runId, "priority", "P2", "dueAt", futureDue, "ftUserId", idA))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 409 KEY_REUSED");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(409);
                assertThat(objectMapper.readTree(ex.getResponseBodyAsString()).path("code").asString())
                        .isEqualTo("KEY_REUSED");
            }

            // === Q25: Full 12-event alarm lifecycle with real MinIO PUT/GET & Q08/Q09/Q10/Q13/Q19/Q30 ===
            ResponseEntity<String> n01Res = restClient.post().uri("/alarms")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "sourceSystem", "GNOC",
                            "externalTicketId", runId + "-MAIN",
                            "externalAlarmId", "A1",
                            "alarmCode", "POWER_FAIL",
                            "targetObject", "BTS_HN_01",
                            "severity", "MAJOR",
                            "title", "Mất nguồn BTS " + runId
                    ))
                    .retrieve().toEntity(String.class);
            assertThat(n01Res.getStatusCode().value()).isEqualTo(201);
            long mainId = objectMapper.readTree(n01Res.getBody()).path("ticketId").asLong();

            // Q19: Assign ALARM without dueAt -> 422
            try {
                restClient.post().uri("/tickets/" + mainId + "/assign")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("expectedVersion", 1, "ftUserId", idA))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 422 missing dueAt");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(422);
            }

            // Step 2: CD assigns A with dueAt -> v2
            JsonNode v2 = objectMapper.readTree(restClient.post().uri("/tickets/" + mainId + "/assign")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 1, "ftUserId", idA, "dueAt", futureDue))
                    .retrieve().body(String.class));
            assertThat(v2.path("version").asLong()).isEqualTo(2L);
            waitForPushCount(mainId, 1);

            // Q08: B cannot view or act on A's WO -> 404
            try {
                restClient.get().uri("/tickets/" + mainId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 404 for B");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(404);
            }

            // Q08: B filtering ftUserId=idA in T02 returns empty page total 0
            JsonNode bFilterA = objectMapper.readTree(restClient.get()
                    .uri("/tickets?ftUserId=" + idA + "&page=0&size=20")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .retrieve().body(String.class));
            assertThat(bFilterA.path("total").asLong()).isZero();

            // Step 3: A rejects -> v3 ReturnReceipt (3 fields only)
            JsonNode v3 = objectMapper.readTree(restClient.post().uri("/tickets/" + mainId + "/reject")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 2, "reason", "Ngoài địa bàn"))
                    .retrieve().body(String.class));
            assertThat(v3.size()).isEqualTo(3);
            assertThat(v3.path("status").asString()).isEqualTo("WAITING_CD");
            assertThat(v3.path("version").asLong()).isEqualTo(3L);

            // Q19: Re-assigning with dueAt when already has dueAt -> 422
            try {
                restClient.post().uri("/tickets/" + mainId + "/assign")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("expectedVersion", 3, "ftUserId", idB, "dueAt", futureDue))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 422 dueAt already set");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(422);
            }

            // Step 4: CD assigns B without dueAt -> v4
            JsonNode v4 = objectMapper.readTree(restClient.post().uri("/tickets/" + mainId + "/assign")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 3, "ftUserId", idB))
                    .retrieve().body(String.class));
            assertThat(v4.path("version").asLong()).isEqualTo(4L);
            waitForPushCount(mainId, 2);

            // Q19: T07 pause before accept -> 409 INVALID_STATE
            try {
                restClient.post().uri("/tickets/" + mainId + "/pause")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("expectedVersion", 4, "reason", "Chưa nhận"))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 409 INVALID_STATE");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(409);
                assertThat(objectMapper.readTree(ex.getResponseBodyAsString()).path("code").asString())
                        .isEqualTo("INVALID_STATE");
            }

            // Steps 5-7: Accept (v5) -> Pause (v6) -> Complete while PAUSED (409) -> Resume (v7)
            restClient.post().uri("/tickets/" + mainId + "/accept")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 4)).retrieve().body(String.class);
            restClient.post().uri("/tickets/" + mainId + "/pause")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 5, "reason", "Chờ cấp điện")).retrieve().body(String.class);
            try {
                restClient.post().uri("/tickets/" + mainId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("expectedVersion", 6, "description", "Xong", "imageKeys", List.of()))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 409 when PAUSED");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(409);
            }
            restClient.post().uri("/tickets/" + mainId + "/resume")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 6)).retrieve().body(String.class);

            // Q10: Blank description + [] -> 422 EVIDENCE_REQUIRED
            try {
                restClient.post().uri("/tickets/" + mainId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("expectedVersion", 7, "description", "   ", "imageKeys", List.of()))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 422 EVIDENCE_REQUIRED");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(422);
                assertThat(objectMapper.readTree(ex.getResponseBodyAsString()).path("code").asString())
                        .isEqualTo("EVIDENCE_REQUIRED");
            }

            // Step 8: Complete text-only -> v8 PENDING_APPROVAL
            JsonNode v8 = objectMapper.readTree(restClient.post().uri("/tickets/" + mainId + "/complete")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 7, "description", "Nguồn ổn định", "imageKeys", List.of()))
                    .retrieve().body(String.class));
            assertThat(v8.path("status").asString()).isEqualTo("PENDING_APPROVAL");
            assertThat(v8.path("version").asLong()).isEqualTo(8L);

            // Q03: ADMIN cannot call T11 -> 403
            try {
                restClient.post().uri("/tickets/" + mainId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("expectedVersion", 8, "decision", "ok"))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 403 for ADMIN on T11");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(403);
            }

            // Step 9: CD not_ok -> v9 WAITING_FT (turn 3)
            JsonNode v9 = objectMapper.readTree(restClient.post().uri("/tickets/" + mainId + "/approve")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 8, "decision", "not_ok", "reason", "Cần ảnh mới", "ftUserId", idB))
                    .retrieve().body(String.class));
            assertThat(v9.path("status").asString()).isEqualTo("WAITING_FT");
            assertThat(v9.path("version").asLong()).isEqualTo(9L);
            assertThat(v9.path("assignmentNo").asLong()).isEqualTo(3L);
            assertThat(v9.path("lastReworkReason").asString()).isEqualTo("Cần ảnh mới");
            waitForPushCount(mainId, 3);

            // Step 10: B must accept again -> v10
            restClient.post().uri("/tickets/" + mainId + "/accept")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 9)).retrieve().body(String.class);

            // Q11: T09 with extra width/height -> 400 BAD_REQUEST
            try {
                restClient.post().uri("/tickets/" + mainId + "/evidence-upload-urls")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"expectedVersion\":10,\"files\":[{\"contentType\":\"image/jpeg\",\"sizeBytes\":1000,\"width\":100}]}")
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 400 for extra width");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(400);
            }

            // Q11: 24MP image rejected by T10 with 422 INVALID_IMAGE
            byte[] img24mp = createJpeg(6000, 4000);
            JsonNode grant24 = objectMapper.readTree(restClient.post().uri("/tickets/" + mainId + "/evidence-upload-urls")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 10, "files", List.of(
                            Map.of("contentType", "image/jpeg", "sizeBytes", img24mp.length))))
                    .retrieve().body(String.class));
            String key24 = grant24.path("uploads").get(0).path("objectKey").asString();
            String put24 = grant24.path("uploads").get(0).path("putUrl").asString();
            putPresigned(put24, img24mp, "image/jpeg");
            try {
                restClient.post().uri("/tickets/" + mainId + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("expectedVersion", 10, "description", "Kèm chữ", "imageKeys", List.of(key24)))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 422 INVALID_IMAGE for 24MP");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(422);
                assertThat(objectMapper.readTree(ex.getResponseBodyAsString()).path("code").asString())
                        .isEqualTo("INVALID_IMAGE");
            }

            // Real valid JPEG upload via T09 + PUT + T10 image-only (Step 11 -> v11)
            byte[] validImg = createJpeg(320, 240);
            JsonNode grantOk = objectMapper.readTree(restClient.post().uri("/tickets/" + mainId + "/evidence-upload-urls")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 10, "files", List.of(
                            Map.of("contentType", "image/jpeg", "sizeBytes", validImg.length))))
                    .retrieve().body(String.class));
            String tmpKey = grantOk.path("uploads").get(0).path("objectKey").asString();
            String tmpPutUrl = grantOk.path("uploads").get(0).path("putUrl").asString();
            putPresigned(tmpPutUrl, validImg, "image/jpeg");

            JsonNode v11 = objectMapper.readTree(restClient.post().uri("/tickets/" + mainId + "/complete")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 10, "imageKeys", List.of(tmpKey)))
                    .retrieve().body(String.class));
            assertThat(v11.path("version").asLong()).isEqualTo(11L);
            assertThat(v11.path("status").asString()).isEqualTo("PENDING_APPROVAL");

            // Q30: Overwrite tmp via still-valid PUT URL must NOT alter finalized image
            byte[] tampered = createJpeg(64, 64);
            putPresigned(tmpPutUrl, tampered, "image/jpeg");

            // Step 12: CD approves ok -> v12 CLOSED
            JsonNode v12 = objectMapper.readTree(restClient.post().uri("/tickets/" + mainId + "/approve")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 11, "decision", "ok"))
                    .retrieve().body(String.class));
            assertThat(v12.path("version").asLong()).isEqualTo(12L);
            assertThat(v12.path("status").asString()).isEqualTo("CLOSED");
            waitForPushCount(mainId, 4);

            // Verify T03 detail: 12 events, 2 evidences (turn 3 desc then turn 2 with reworkReason), final image intact
            JsonNode detail = objectMapper.readTree(restClient.get().uri("/tickets/" + mainId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .retrieve().body(String.class));
            assertThat(detail.path("events").size()).isEqualTo(12);
            assertThat(detail.path("evidences").size()).isEqualTo(2);
            assertThat(detail.path("evidences").get(0).path("assignmentNo").asLong()).isEqualTo(3L);
            assertThat(detail.path("evidences").get(1).path("assignmentNo").asLong()).isEqualTo(2L);
            assertThat(detail.path("evidences").get(1).path("reworkReason").asString()).isEqualTo("Cần ảnh mới");

            String finalGetUrl = detail.path("evidences").get(0).path("images").get(0).path("getUrl").asString();
            byte[] downloaded = getPresigned(finalGetUrl);
            assertThat(downloaded).isEqualTo(validImg);

            // Verify 4 business pushes for mainId to test devices rowA/rowB: ASSIGNED(A), ASSIGNED(B), REASSIGNED(B), CLOSED(B)
            List<PushDeliveryRecord> mainPushes = recordingGateway().snapshot().stream()
                    .filter(r -> Long.valueOf(mainId).equals(r.ticketId()))
                    .filter(r -> Long.valueOf(rowA).equals(r.deviceRowId()) || Long.valueOf(rowB).equals(r.deviceRowId()))
                    .toList();
            assertThat(mainPushes).hasSize(4);
            assertThat(mainPushes.get(0).type()).isEqualTo(PushType.ASSIGNED);
            assertThat(mainPushes.get(0).userId()).isEqualTo(idA);
            assertThat(mainPushes.get(1).type()).isEqualTo(PushType.ASSIGNED);
            assertThat(mainPushes.get(1).userId()).isEqualTo(idB);
            assertThat(mainPushes.get(2).type()).isEqualTo(PushType.REASSIGNED);
            assertThat(mainPushes.get(2).userId()).isEqualTo(idB);
            assertThat(mainPushes.get(3).type()).isEqualTo(PushType.CLOSED);
            assertThat(mainPushes.get(3).userId()).isEqualTo(idB);

            // === Q28 / E25: N01 arrives between PUT and T10 -> 409 VERSION_CONFLICT, re-PUT & complete ===
            JsonNode e25Wo = objectMapper.readTree(restClient.post().uri("/alarms")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("sourceSystem", "GNOC", "externalTicketId", runId + "-E25", "externalAlarmId", "A1",
                            "alarmCode", "POWER_FAIL", "targetObject", "BTS_HN_01", "severity", "MAJOR", "title", "E25"))
                    .retrieve().body(String.class));
            long e25Id = e25Wo.path("ticketId").asLong();
            restClient.post().uri("/tickets/" + e25Id + "/assign")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 1, "ftUserId", idB, "dueAt", futureDue))
                    .retrieve().body(String.class);
            restClient.post().uri("/tickets/" + e25Id + "/accept")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 2)).retrieve().body(String.class);
            JsonNode g1 = objectMapper.readTree(restClient.post().uri("/tickets/" + e25Id + "/evidence-upload-urls")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 3, "files", List.of(
                            Map.of("contentType", "image/jpeg", "sizeBytes", validImg.length))))
                    .retrieve().body(String.class));
            putPresigned(g1.path("uploads").get(0).path("putUrl").asString(), validImg, "image/jpeg");

            // N01 A2 arrives -> version becomes 4
            JsonNode e25AfterAlarm = objectMapper.readTree(restClient.post().uri("/alarms")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtCd)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("sourceSystem", "GNOC", "externalTicketId", runId + "-E25", "externalAlarmId", "A2",
                            "alarmCode", "BATTERY_LOW", "targetObject", "BTS_HN_01", "severity", "CRITICAL", "title", "E25 A2"))
                    .retrieve().body(String.class));
            assertThat(e25AfterAlarm.path("version").asLong()).isEqualTo(4L);

            // T10 with old version 3 -> 409 VERSION_CONFLICT
            try {
                restClient.post().uri("/tickets/" + e25Id + "/complete")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("expectedVersion", 3, "imageKeys", List.of(
                                g1.path("uploads").get(0).path("objectKey").asString())))
                        .retrieve().toEntity(String.class);
                throw new AssertionError("Expected 409 VERSION_CONFLICT");
            } catch (HttpClientErrorException ex) {
                assertThat(ex.getStatusCode().value()).isEqualTo(409);
                JsonNode err = objectMapper.readTree(ex.getResponseBodyAsString());
                assertThat(err.path("code").asString()).isEqualTo("VERSION_CONFLICT");
                assertThat(err.path("currentVersion").asLong()).isEqualTo(4L);
            }

            // Re-issue T09 at v4, PUT and complete -> v5
            JsonNode g2 = objectMapper.readTree(restClient.post().uri("/tickets/" + e25Id + "/evidence-upload-urls")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 4, "files", List.of(
                            Map.of("contentType", "image/jpeg", "sizeBytes", validImg.length))))
                    .retrieve().body(String.class));
            putPresigned(g2.path("uploads").get(0).path("putUrl").asString(), validImg, "image/jpeg");
            JsonNode e25Done = objectMapper.readTree(restClient.post().uri("/tickets/" + e25Id + "/complete")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtB)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("expectedVersion", 4, "imageKeys", List.of(
                            g2.path("uploads").get(0).path("objectKey").asString())))
                    .retrieve().body(String.class));
            assertThat(e25Done.path("version").asLong()).isEqualTo(5L);
            assertThat(e25Done.path("status").asString()).isEqualTo("PENDING_APPROVAL");
        } finally {
            restClient.delete().uri("/devices/" + rowA)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin).retrieve().toBodilessEntity();
            restClient.delete().uri("/devices/" + rowB)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtAdmin).retrieve().toBodilessEntity();
        }
    }
}
