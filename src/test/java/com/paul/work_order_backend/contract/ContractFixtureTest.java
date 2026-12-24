package com.paul.work_order_backend.contract;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.common.ErrorCode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** contracts/fixtures against the schemas of contracts/openapi.yaml. How the server answers the invalid ones: ContractFixtureIT. */
class ContractFixtureTest {

    private static final Path FIXTURES = Path.of("contracts/fixtures");

    /** Fixture name to schema. The wo-seven-states file holds only WoDto. */
    private static final Map<String, String> SCHEMAS = Map.ofEntries(
            entry("alarmNewLeadingZero", "AlarmRequest"),
            entry("alarmUpgradePriority", "AlarmRequest"),
            entry("alarmDuplicateReplay", "AlarmRequest"),
            entry("historyPageMultiTurn", "HistoryPage"),
            entry("scheduleAssignedDirectly", "WoDto"),
            entry("scheduleFtInactiveFallback", "WoDto"),
            entry("summaryDto", "SummaryDto"),
            entry("loginRequest", "LoginRequest"),
            entry("loginResponse", "LoginResponse"),
            entry("logoutWithDevice", "LogoutRequest"),
            entry("logoutSessionOnly", "LogoutRequest"),
            entry("registerDeviceRequest", "RegisterDeviceRequest"),
            entry("registeredDeviceDto", "RegisteredDeviceDto"),
            entry("devicePage", "DevicePage"),
            entry("testPushResultMock", "TestPushResult"),
            entry("assignWithDueAt", "AssignRequest"),
            entry("assignWithoutDueAt", "AssignRequest"),
            entry("rejectFtReturnReceipt", "ReturnReceipt"),
            entry("rejectCdWoDto", "WoDto"),
            entry("completeTextOnly", "CompleteRequest"),
            entry("completeImageOnly", "CompleteRequest"),
            entry("completeBoth", "CompleteRequest"),
            entry("approveOk", "ApproveRequest"),
            entry("approveNotOk", "ApproveRequest"),
            entry("woDetailDto", "WoDetailDto"));

    /** The error table of docs/wo-be/04-API-CONTRACT.md section 7. */
    private static final Map<String, Integer> ERROR_TABLE = Map.ofEntries(
            entry("BAD_REQUEST", 400),
            entry("UNAUTHENTICATED", 401),
            entry("FORBIDDEN", 403),
            entry("NOT_FOUND", 404),
            entry("VERSION_CONFLICT", 409),
            entry("INVALID_STATE", 409),
            entry("KEY_REUSED", 409),
            entry("USERNAME_TAKEN", 409),
            entry("DEVICE_UNAVAILABLE", 409),
            entry("STALE_DEVICE_REGISTRATION", 409),
            entry("VALIDATION_ERROR", 422),
            entry("EVIDENCE_REQUIRED", 422),
            entry("INVALID_IMAGE", 422),
            entry("INVALID_FT", 422),
            entry("INVALID_CRON", 422),
            entry("STORAGE_UNAVAILABLE", 503),
            entry("PUSH_UNAVAILABLE", 503),
            entry("WRITE_BUSY", 503));

    private final JsonNode contract = YAMLMapper.builder().build().readTree(Path.of("contracts/openapi.yaml").toFile());

    @Test
    void everyValidFixtureMatchesItsSchema() throws Exception {
        try (Stream<Path> files = Files.list(FIXTURES.resolve("valid"))) {
            for (Path file : files.toList()) {
                boolean onlyWoDto = file.getFileName().toString().equals("wo-seven-states.json");
                for (Map.Entry<String, JsonNode> fixture : read(file).properties()) {
                    String schema = onlyWoDto ? "WoDto" : SCHEMAS.get(fixture.getKey());
                    assertThat(schema).as("no schema named here for fixture " + fixture.getKey()).isNotNull();
                    assertThat(problems(schema, fixture.getValue())).as(file.getFileName() + " " + fixture.getKey()).isEmpty();
                }
            }
        }
    }

    @Test
    void theSevenStatesAreAllThereUnderTheirOwnName() {
        JsonNode states = read(FIXTURES.resolve("valid/wo-seven-states.json"));
        assertThat(states.propertyNames()).containsExactlyInAnyOrder("WAITING_CD", "WAITING_FT", "IN_PROGRESS", "PAUSED",
                "PENDING_APPROVAL", "CLOSED", "REJECTED_BY_CD");
        states.properties().forEach(s -> assertThat(s.getValue().path("status").asString()).isEqualTo(s.getKey()));
    }

    @Test
    void errorFixturesCoverTheWholeErrorTable() {
        Map<String, Integer> found = new HashMap<>();
        for (Map.Entry<String, JsonNode> fixture : read(FIXTURES.resolve("errors/api-errors.json")).properties()) {
            JsonNode error = fixture.getValue();
            String code = error.path("code").asString();
            assertThat(problems("ApiError", error)).as(fixture.getKey()).isEmpty();
            assertThat(fixture.getKey()).as("named status_CODE").matches("\\d{3}_" + code + "(_.+)?");
            assertThat(error.path("currentVersion").isNull()).as(fixture.getKey() + " currentVersion").isEqualTo(!code.equals("VERSION_CONFLICT"));
            found.put(code, Integer.valueOf(fixture.getKey().substring(0, 3)));
        }
        assertThat(found).containsExactlyInAnyOrderEntriesOf(ERROR_TABLE);
        List<String> known = Stream.of(ErrorCode.values()).map(Enum::name).filter(c -> !c.equals("INTERNAL_ERROR")).toList();
        assertThat(ERROR_TABLE.keySet()).as("codes of the application").containsExactlyInAnyOrderElementsOf(known);
    }

    @Test
    void theSchemaRefusesEachInvalidFixtureForTheIntendedReason() {
        JsonNode invalid = read(FIXTURES.resolve("invalid/invalid-requests.json"));
        assertThat(invalid.propertyNames()).containsExactlyInAnyOrder("completeBlankAndEmptyImages", "uploadRequestWithForbiddenDimensions",
                "registerDeviceMissingSeq", "registerDeviceStringSeq", "approveOkWithExtraFt");
        assertThat(problems("UploadRequest", invalid.path("uploadRequestWithForbiddenDimensions"))).containsExactlyInAnyOrder(
                "$.files[0].width is not in the contract", "$.files[0].height is not in the contract");
        assertThat(problems("RegisterDeviceRequest", invalid.path("registerDeviceMissingSeq")))
                .containsExactly("$.registrationSeq is missing");
        assertThat(problems("RegisterDeviceRequest", invalid.path("registerDeviceStringSeq")))
                .containsExactly("$.registrationSeq is not an integer");
        assertThat(problems("ApproveRequest", invalid.path("approveOkWithExtraFt"))).containsExactly("$ matches 0 oneOf options instead of 1");
        assertThat(problems("ApproveOkRequest", invalid.path("approveOkWithExtraFt"))).containsExactly("$.ftUserId is not in the contract");
        // A rule between two fields, which the schema cannot say: only the server refuses it
        assertThat(problems("CompleteRequest", invalid.path("completeBlankAndEmptyImages"))).isEmpty();
    }

    private List<String> problems(String schema, JsonNode value) {
        JsonNode found = contract.path("components").path("schemas").path(schema);
        assertThat(found.isMissingNode()).as("schema " + schema).isFalse();
        return ContractSchema.problems(contract, found, value);
    }

    private static JsonNode read(Path file) {
        return new ObjectMapper().readTree(file.toFile());
    }
}
