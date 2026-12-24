package com.paul.work_order_backend.evidence;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Reply;
import com.paul.work_order_backend.support.WoApi.Upload;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import tools.jackson.databind.JsonNode;

/** Evidence branches of docs/wo-be/12-TEST-PLAN.md Q10, Q11 and Q13 with real MinIO and Redis (F01: BE-005). */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class EvidenceSubmitIT extends BaseIntegrationIT {

    private WoApi api;
    private Actor cd;
    private Actor ftA;
    private Actor ftB;
    private byte[] jpeg;

    @BeforeAll
    void createPeople(@Autowired ApplicationContext app) throws Exception {
        api = new WoApi(port, app);
        cd = api.cd();
        ftA = api.newFtWithDevice("a");
        ftB = api.newFtWithDevice("b");
        jpeg = WoApi.image("jpg", 320, 240);
    }

    @AfterAll
    void removePeople() {
        api.close();
    }

    // ---------------------------------------------------------------- Q10

    @Test
    void q10_textAndARealImageMakeOneEvidence() throws Exception {
        long id = api.acceptedTicket(ftA);
        String key = api.upload(ftA, id, 3, jpeg);
        JsonNode done = api.command(ftA, id, "complete", 3, "\"description\":\"Đã đo điện áp\"," + WoApi.keys(key)).ok(200);
        assertThat(done.path("status").asString()).isEqualTo("PENDING_APPROVAL");
        assertThat(done.path("version").asLong()).isEqualTo(4);
        JsonNode evidences = api.detail(cd, id).ok(200).path("evidences");
        assertThat(evidences.size()).isEqualTo(1);
        assertThat(evidences.get(0).path("description").asString()).isEqualTo("Đã đo điện áp");
        assertThat(evidences.get(0).path("images").size()).isEqualTo(1);
        assertShown(evidences.get(0).path("images").get(0), jpeg);
        assertThat(api.actions(id)).containsOnlyOnce("COMPLETED");
    }

    // ---------------------------------------------------------------- Q11

    @Test
    void q11_sizeOverTheLimitIsRefusedAtT09AndAgainAtT10() throws Exception {
        long id = api.acceptedTicket(ftA);
        api.askUpload(ftA, id, 3, WoApi.file("image/jpeg", 5_242_881)).fails(422, "VALIDATION_ERROR").at("files[0].sizeBytes");
        // The signed PUT does not limit the size, so T10 must: once over 5 MiB, once just over the declared size
        byte[] tooBig = Arrays.copyOf(jpeg, 5_242_881);
        refused(id, putAs(id, "image/jpeg", 5_242_880, tooBig));
        refused(id, putAs(id, "image/jpeg", jpeg.length, Arrays.copyOf(jpeg, jpeg.length + 1)));
        refused(id, putAs(id, "image/jpeg", jpeg.length + 1, jpeg));
        stillAcceptsAGoodImage(id);
    }

    @Test
    void q11_contentThatIsNotTheDeclaredTypeIsRefused() throws Exception {
        long id = api.acceptedTicket(ftA);
        api.askUpload(ftA, id, 3, WoApi.file("image/gif", 100)).fails(422, "INVALID_IMAGE").at("files");
        byte[] png = WoApi.image("png", 320, 240);
        refused(id, putAs(id, "image/jpeg", png.length, png));
        refused(id, putAs(id, "image/png", jpeg.length, jpeg));
        byte[] text = "không phải ảnh".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        refused(id, putAs(id, "image/jpeg", text.length, text));
        byte[] cut = Arrays.copyOf(jpeg, 30);
        refused(id, putAs(id, "image/jpeg", cut.length, cut));
        Upload u = api.grant(ftA, id, 3, "image/jpeg", jpeg.length);
        assertThat(api.put(u.putUrl(), jpeg, "image/png")).as("PUT with another Content-Type than the signed one").isEqualTo(403);
        refused(id, u.key());
        stillAcceptsAGoodImage(id);
    }

    @Test
    void q11_duplicateOrForeignKeysAreRefused() throws Exception {
        long id = api.acceptedTicket(ftA);
        String good = api.upload(ftA, id, 3, jpeg);
        refused(id, good, good);
        long ofB = api.acceptedTicket(ftB);
        refused(id, api.upload(ftB, ofB, 3, jpeg));
        long otherOfA = api.acceptedTicket(ftA);
        refused(id, api.upload(ftA, otherOfA, 3, jpeg));
        api.command(ftA, id, "complete", 3, WoApi.keys(good)).ok(200);
    }

    @Test
    void q11_keysOfAnEarlierTurnAreRefusedForTheSameAndForAnotherFt() throws Exception {
        long id = api.acceptedTicket(ftA);
        String turn1 = api.upload(ftA, id, 3, jpeg);
        api.command(ftA, id, "complete", 3, "\"description\":\"Lượt 1\"").ok(200);
        rework(id, 4, ftA, "Làm lại");
        api.command(ftA, id, "accept", 5, "").ok(200);
        refusedAt(ftA, id, 6, turn1);
        String turn2 = api.upload(ftA, id, 6, jpeg);
        api.command(ftA, id, "complete", 6, "\"description\":\"Lượt 2\"").ok(200);
        rework(id, 7, ftB, "Giao người khác");
        api.command(ftB, id, "accept", 8, "").ok(200);
        refusedAt(ftB, id, 9, turn2);
        api.command(ftB, id, "complete", 9, WoApi.keys(api.upload(ftB, id, 9, jpeg))).ok(200);
    }

    @Test
    void q11_twentyMegapixelsPassAndTwentyFourDoNotEvenWithText() throws Exception {
        long id = api.acceptedTicket(ftA);
        byte[] mp20 = WoApi.image("jpg", 5000, 4000);
        byte[] mp24 = WoApi.image("jpg", 6000, 4000);
        assertThat(mp24.length).as("only the pixel count is wrong").isLessThan(5_242_880);
        String big = api.upload(ftA, id, 3, mp24);
        refused(id, big);
        String ok20 = api.upload(ftA, id, 3, mp20);
        refused(id, ok20, big);
        api.command(ftA, id, "complete", 3, WoApi.keys(ok20)).ok(200);
        assertShown(api.detail(cd, id).ok(200).path("evidences").get(0).path("images").get(0), mp20);
    }

    @Test
    void q11_t09RefusesWidthAndHeight() throws Exception {
        long id = api.acceptedTicket(ftA);
        String before = api.state(id);
        for (String extra : List.of("\"width\":100", "\"height\":100", "\"width\":100,\"height\":100", "\"width\":null")) {
            api.askUpload(ftA, id, 3, "{\"contentType\":\"image/jpeg\",\"sizeBytes\":100," + extra + "}").fails(400, "BAD_REQUEST");
        }
        assertThat(api.state(id)).isEqualTo(before);
    }

    private String putAs(long id, String declaredType, long declaredSize, byte[] bytes) throws Exception {
        Upload u = api.grant(ftA, id, 3, declaredType, declaredSize);
        assertThat(api.put(u.putUrl(), bytes, declaredType)).as("PUT").isEqualTo(200);
        return u.key();
    }

    private void refused(long id, String... keys) throws Exception {
        refusedAt(ftA, id, 3, keys);
    }

    /** Refused alone and with a valid description: text must not let a bad image through. */
    private void refusedAt(Actor ft, long id, long version, String... keys) throws Exception {
        String before = api.state(id);
        for (String text : List.of("", "\"description\":\"Kèm chữ\",")) {
            api.command(ft, id, "complete", version, text + WoApi.keys(keys)).fails(422, "INVALID_IMAGE").at("imageKeys");
        }
        assertThat(api.state(id)).isEqualTo(before);
    }

    private void stillAcceptsAGoodImage(long id) throws Exception {
        api.command(ftA, id, "complete", 3, WoApi.keys(api.upload(ftA, id, 3, jpeg))).ok(200);
    }

    // ---------------------------------------------------------------- Q13

    @Test
    void q13_reworkByTheSameFtNeedsANewAcceptAndKeepsBothTurns() throws Exception {
        long id = api.acceptedTicket(ftA);
        api.command(ftA, id, "complete", 3, "\"description\":\"Bản 1\"," + WoApi.keys(api.upload(ftA, id, 3, jpeg))).ok(200);
        JsonNode back = rework(id, 4, ftA, "Ảnh mờ");
        assertThat(back.path("status").asString()).isEqualTo("WAITING_FT");
        assertThat(back.path("ftUserId").asLong()).isEqualTo(ftA.id());
        assertThat(back.path("assignmentNo").asLong()).isEqualTo(2);
        assertThat(api.actions(id)).containsOnlyOnce("REASSIGNED");
        assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + ftA.id(), "REASSIGNED:" + ftA.id());

        String before = api.state(id);
        api.command(ftA, id, "complete", 5, "\"description\":\"Chưa nhận\"").fails(409, "INVALID_STATE");
        api.command(ftA, id, "complete", 3, "\"description\":\"Bản 1\"").fails(409, "VERSION_CONFLICT");
        api.command(cd, id, "approve", 4, "\"decision\":\"not_ok\",\"reason\":\"Ảnh mờ\",\"ftUserId\":" + ftA.id())
                .fails(409, "VERSION_CONFLICT");
        assertThat(api.state(id)).isEqualTo(before);

        api.command(ftA, id, "accept", 5, "").ok(200);
        api.command(ftA, id, "complete", 6, "\"description\":\"Bản 2\"").ok(200);
        for (Actor reader : List.of(cd, ftA)) {
            JsonNode shown = api.detail(reader, id).ok(200).path("evidences");
            assertThat(shown.valueStream().map(EvidenceSubmitIT::summary).toList())
                    .containsExactly("2|Bản 2|0|null", "1|Bản 1|1|Ảnh mờ");
            assertShown(shown.get(1).path("images").get(0), jpeg);
        }
    }

    @Test
    void q13_reworkByAnotherFtHidesTheFirstFtsEvidence() throws Exception {
        long id = api.acceptedTicket(ftA);
        String secret = "Mô tả riêng của A " + api.run;
        api.command(ftA, id, "complete", 3, "\"description\":\"" + secret + "\"," + WoApi.keys(api.upload(ftA, id, 3, jpeg))).ok(200);
        rework(id, 4, ftB, "Chuyển người");
        assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + ftA.id(), "REASSIGNED:" + ftB.id());

        api.detail(ftA, id).fails(404, "NOT_FOUND");
        api.command(ftA, id, "accept", 5, "").fails(404, "NOT_FOUND");
        api.command(ftB, id, "complete", 5, "\"description\":\"Chưa nhận\"").fails(409, "INVALID_STATE");
        hidesTheWorkOfA(api.detail(ftB, id), secret, 0);

        api.command(ftB, id, "accept", 5, "").ok(200);
        api.command(ftB, id, "complete", 6, "\"description\":\"Bản của B\"").ok(200);
        hidesTheWorkOfA(api.detail(ftB, id), secret, 1);
        rework(id, 7, ftB, "Thiếu ảnh");
        api.command(ftB, id, "accept", 8, "").ok(200);
        api.command(ftB, id, "complete", 9, "\"description\":\"Bản cuối\"").ok(200);
        hidesTheWorkOfA(api.detail(ftB, id), secret, 2);
        assertThat(api.detail(cd, id).ok(200).path("evidences").valueStream().map(EvidenceSubmitIT::summary).toList())
                .containsExactly("3|Bản cuối|0|null", "2|Bản của B|0|Thiếu ảnh", "1|" + secret + "|1|Chuyển người");
    }

    private void hidesTheWorkOfA(Reply seenByB, String secret, int ownEvidences) {
        JsonNode evidences = seenByB.ok(200).path("evidences");
        assertThat(evidences.size()).isEqualTo(ownEvidences);
        assertThat(evidences.valueStream().map(e -> e.path("submittedBy").asLong())).allMatch(by -> by == ftB.id());
        assertThat(seenByB.raw()).doesNotContain(secret).doesNotContain("final/");
    }

    private JsonNode rework(long id, long version, Actor to, String reason) throws Exception {
        return api.command(cd, id, "approve", version, "\"decision\":\"not_ok\",\"reason\":\"" + reason + "\",\"ftUserId\":" + to.id()).ok(200);
    }

    private static String summary(JsonNode e) {
        return e.path("assignmentNo").asLong() + "|" + e.path("description").asString() + "|" + e.path("images").size() + "|"
                + (e.path("reworkReason").isNull() ? null : e.path("reworkReason").asString());
    }

    private void assertShown(JsonNode image, byte[] expected) throws Exception {
        assertThat(image.path("objectKey").asString()).startsWith("final/");
        var got = api.get(image.path("getUrl").asString());
        assertThat(got.statusCode()).isEqualTo(200);
        assertThat(got.body()).isEqualTo(expected);
    }
}
