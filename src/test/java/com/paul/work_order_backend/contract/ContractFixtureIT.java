package com.paul.work_order_backend.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import com.paul.work_order_backend.support.WoApi;
import com.paul.work_order_backend.support.WoApi.Actor;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** The real server refuses each fixture of contracts/fixtures/invalid with the intended code, and writes nothing. */
class ContractFixtureIT extends BaseIntegrationIT {

    @Autowired
    private ApplicationContext context;
    private WoApi api;
    private final JsonNode invalid = new ObjectMapper().readTree(Path.of("contracts/fixtures/invalid/invalid-requests.json").toFile());

    @BeforeEach
    void open() {
        api = new WoApi(port, context);
    }

    @AfterEach
    void close() {
        api.close();
    }

    @Test
    void invalidFixturesAreRefusedForTheIntendedReason() throws Exception {
        Actor ft = api.newFt("fix");
        api.send("POST", "/devices", ft, body("registerDeviceMissingSeq", 0)).fails(422, "VALIDATION_ERROR").at("registrationSeq");
        api.send("POST", "/devices", ft, body("registerDeviceStringSeq", 0)).fails(400, "BAD_REQUEST");
        assertThat(api.count("SELECT COUNT(*) FROM user_devices WHERE user_id = ?", ft.id())).isZero();

        long working = api.acceptedTicket(ft);
        String before = api.state(working);
        api.send("POST", "/tickets/" + working + "/complete", ft, body("completeBlankAndEmptyImages", 3)).fails(422, "EVIDENCE_REQUIRED");
        api.send("POST", "/tickets/" + working + "/evidence-upload-urls", ft, body("uploadRequestWithForbiddenDimensions", 3))
                .fails(400, "BAD_REQUEST");
        assertThat(api.state(working)).isEqualTo(before);

        long submitted = api.submittedTicket(ft);
        before = api.state(submitted);
        api.send("POST", "/tickets/" + submitted + "/approve", api.cd(), body("approveOkWithExtraFt", 4)).fails(400, "BAD_REQUEST");
        assertThat(api.state(submitted)).isEqualTo(before);
    }

    /** The fixture, with the version the work order really has: only the intended mistake is left. */
    private String body(String name, long version) {
        ObjectNode body = (ObjectNode) invalid.path(name).deepCopy();
        assertThat(body.isEmpty()).isFalse();
        if (version > 0) {
            body.put("expectedVersion", version);
        }
        return body.toString();
    }
}
