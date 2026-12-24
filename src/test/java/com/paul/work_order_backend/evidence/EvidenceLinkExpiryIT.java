package com.paul.work_order_backend.evidence;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import com.paul.work_order_backend.support.WoApi.Upload;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/** Q12: expired links and a lost T10 answer, with links that really expire (4 seconds instead of 600). */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestPropertySource(properties = {"app.storage.presign-ttl-seconds=4", "spring.datasource.hikari.maximum-pool-size=4"})
class EvidenceLinkExpiryIT extends BaseIntegrationIT {

    private WoApi api;
    private Actor cd;
    private Actor ft;
    private byte[] jpeg;

    @BeforeAll
    void createPeople(@Autowired ApplicationContext app) throws Exception {
        api = new WoApi(port, app);
        cd = api.cd();
        ft = api.newFtWithDevice("a");
        jpeg = WoApi.image("jpg", 320, 240);
    }

    @AfterAll
    void removePeople() {
        api.close();
    }

    @Test
    void q12_expiredPutLinkIsUselessAndANewOneWorks() throws Exception {
        long id = api.acceptedTicket(ft);
        Upload unused = api.grant(ft, id, 3, "image/jpeg", jpeg.length);
        String uploadedInTime = api.upload(ft, id, 3, jpeg);
        waitUntilExpired(unused.expiresAt(), 1);
        assertThat(api.put(unused.putUrl(), jpeg, "image/jpeg")).as("PUT with the expired link").isEqualTo(403);
        String before = api.state(id);
        for (String key : new String[] {unused.key(), uploadedInTime}) {
            api.command(ft, id, "complete", 3, WoApi.keys(key)).fails(422, "INVALID_IMAGE").at("imageKeys");
        }
        assertThat(api.state(id)).isEqualTo(before);

        String fresh = api.upload(ft, id, 3, jpeg);
        assertThat(fresh).isNotIn(unused.key(), uploadedInTime);
        api.command(ft, id, "complete", 3, WoApi.keys(fresh)).ok(200);
        assertThat(api.get(shownImage(id).path("getUrl").asString()).body()).isEqualTo(jpeg);
    }

    @Test
    void q12_expiredGetLinkIsReplacedByReadingT03Again() throws Exception {
        long id = api.acceptedTicket(ft);
        api.command(ft, id, "complete", 3, WoApi.keys(api.upload(ft, id, 3, jpeg))).ok(200);
        JsonNode first = shownImage(id);
        assertThat(api.get(first.path("getUrl").asString()).statusCode()).as("while valid").isEqualTo(200);
        waitUntilExpired(first.path("expiresAt").asString(), 1);
        assertThat(api.get(first.path("getUrl").asString()).statusCode()).as("expired").isEqualTo(403);
        JsonNode second = shownImage(id);
        assertThat(second.path("objectKey").asString()).isEqualTo(first.path("objectKey").asString());
        assertThat(api.get(second.path("getUrl").asString()).body()).isEqualTo(jpeg);
    }

    /** The phone sends T10, then loses the network before the answer. */
    @Test
    void q12_afterALostT10AnswerReloadingShowsTheResultAndRepeatingAddsNothing() throws Exception {
        long id = api.acceptedTicket(ft);
        String body = "{\"expectedVersion\":3,\"description\":\"Xong\"," + WoApi.keys(api.upload(ft, id, 3, jpeg)) + "}";
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        try (Socket phone = new Socket("127.0.0.1", port)) {
            phone.getOutputStream().write(("POST /tickets/" + id + "/complete HTTP/1.1\r\nHost: 127.0.0.1:" + port
                    + "\r\nAuthorization: Bearer " + ft.jwt() + "\r\nContent-Type: application/json\r\nContent-Length: " + bytes.length
                    + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            phone.getOutputStream().write(bytes);
            phone.getOutputStream().flush();
        }
        Instant deadline = Instant.now().plusSeconds(10);
        JsonNode reloaded = api.detail(ft, id).ok(200);
        while (reloaded.path("version").asLong() == 3 && Instant.now().isBefore(deadline)) {
            Thread.sleep(50);
            reloaded = api.detail(ft, id).ok(200);
        }
        assertThat(reloaded.path("status").asString()).isEqualTo("PENDING_APPROVAL");
        assertThat(reloaded.path("evidences").size()).isEqualTo(1);
        assertThat(reloaded.path("evidences").get(0).path("images").size()).isEqualTo(1);

        String before = api.state(id);
        var repeated = api.send("POST", "/tickets/" + id + "/complete", ft, body).fails(409, "VERSION_CONFLICT");
        assertThat(repeated.json().path("currentVersion").asLong()).isEqualTo(4);
        assertThat(api.state(id)).isEqualTo(before);
        assertThat(api.actions(id)).containsOnlyOnce("COMPLETED");
        assertThat(api.pushes(id)).containsExactly("ASSIGNED:" + ft.id());
    }

    private JsonNode shownImage(long id) throws Exception {
        return api.detail(cd, id).ok(200).path("evidences").get(0).path("images").get(0);
    }

    private static void waitUntilExpired(String expiresAt, int marginSeconds) throws InterruptedException {
        Instant end = OffsetDateTime.parse(expiresAt).toInstant().plusSeconds(marginSeconds);
        assertThat(end).as("link lifetime comes from the test setting").isBefore(Instant.now().plusSeconds(10));
        while (Instant.now().isBefore(end)) {
            Thread.sleep(50);
        }
    }
}
