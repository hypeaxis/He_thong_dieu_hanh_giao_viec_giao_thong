package com.paul.work_order_backend.contract;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.support.BaseIntegrationIT;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

class OpenApiParityIT extends BaseIntegrationIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void q01_runtimeOpenApiShouldMatchContractB01ExactlyAndCheckCorsAndT03QueryReject() throws Exception {
        // 1. Load B01 artifact
        YAMLMapper yamlMapper = YAMLMapper.builder().build();
        JsonNode contractDoc = yamlMapper.readTree(Path.of("contracts/openapi.yaml").toFile());
        Set<String> contractOps = extractOperations(contractDoc);
        assertThat(contractOps).hasSize(26);

        // 2. Fetch runtime /v3/api-docs
        ResponseEntity<String> runtimeRes = restClient.get().uri("/v3/api-docs").retrieve().toEntity(String.class);
        assertThat(runtimeRes.getStatusCode().value()).isEqualTo(200);
        JsonNode runtimeDoc = objectMapper.readTree(runtimeRes.getBody());
        assertThat(runtimeDoc.path("info").path("version").asString()).isEqualTo("1.1.1");

        Set<String> runtimeOps = extractOperations(runtimeDoc);
        assertThat(runtimeOps).containsExactlyInAnyOrderElementsOf(contractOps);

        // 3. CORS preflight with allowed origin
        ResponseEntity<Void> corsOk = restClient.options().uri("/auth/login")
                .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,Content-Type,Idempotency-Key")
                .retrieve().toBodilessEntity();
        assertThat(corsOk.getStatusCode().value()).isEqualTo(200);
        assertThat(corsOk.getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .isEqualTo("http://localhost:3000");

        // 4. T03 with pagination query params must return 400 BAD_REQUEST
        String cdJwt = objectMapper.readTree(restClient.post().uri("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", "cd.demo", "password", envOrFail("SEED_CD_PASSWORD")))
                .retrieve().body(String.class)).path("accessToken").asString();
        try {
            restClient.get().uri("/tickets/1?page=0&size=10")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + cdJwt)
                    .retrieve().toEntity(String.class);
            throw new AssertionError("Expected 400 for T03 with page/size");
        } catch (HttpClientErrorException ex) {
            assertThat(ex.getStatusCode().value()).isEqualTo(400);
            assertThat(objectMapper.readTree(ex.getResponseBodyAsString()).path("code").asString())
                    .isEqualTo("BAD_REQUEST");
        }

        // 5. DB integrity audit queries from docs/wo-be/03-DATABASE.md section 6
        List<Map<String, Object>> dupAlarms = jdbcTemplate.queryForList("""
                SELECT source_system, external_ticket_id, COUNT(*) AS copies
                FROM work_orders WHERE source = 'ALARM'
                GROUP BY source_system, external_ticket_id HAVING COUNT(*) > 1
                """);
        List<Map<String, Object>> dupEvidences = jdbcTemplate.queryForList("""
                SELECT ticket_id, assignment_no, COUNT(*) AS copies
                FROM wo_evidences
                GROUP BY ticket_id, assignment_no HAVING COUNT(*) > 1
                """);
        assertThat(dupAlarms).isEmpty();
        assertThat(dupEvidences).isEmpty();
    }

    /**
     * Differences accepted on purpose, one per line, each with its reason. A line that no longer matches fails the test,
     * so an old exception cannot hide a new mismatch.
     */
    private static final Map<OpenApiDiff.Diff, String> ACCEPTED = Map.of();

    @Test
    void runtimeDocumentShouldMeanTheSameAsTheContractForAll26Apis() throws Exception {
        JsonNode contract = contract();
        JsonNode runtime = objectMapper.readTree(restClient.get().uri("/v3/api-docs").retrieve().body(String.class));
        assertThat(OpenApiDiff.operations(contract)).hasSize(26);

        List<OpenApiDiff.Diff> diffs = OpenApiDiff.compare(contract, runtime);
        assertThat(diffs)
                .as("%d differences:%n%s", diffs.size(), diffs.stream().map(Object::toString).collect(Collectors.joining("\n")))
                .containsExactlyInAnyOrderElementsOf(ACCEPTED.keySet());
    }

    /** Proof that the comparison sees a single changed status code, on a copy of the contract. */
    @Test
    void oneChangedStatusCodeInACopyOfTheContractShouldBeReported() throws Exception {
        JsonNode runtime = objectMapper.readTree(restClient.get().uri("/v3/api-docs").retrieve().body(String.class));
        List<OpenApiDiff.Diff> before = OpenApiDiff.compare(contract(), runtime);

        JsonNode copy = contract();
        ObjectNode responses = (ObjectNode) copy.path("paths").path("/devices/{id}").path("delete").path("responses");
        responses.set("200", responses.remove("204"));

        List<OpenApiDiff.Diff> added = new ArrayList<>(OpenApiDiff.compare(copy, runtime));
        added.removeAll(before);
        assertThat(added).containsExactlyInAnyOrder(
                new OpenApiDiff.Diff("DELETE /devices/{id}", "responses.200", "present", "absent"),
                new OpenApiDiff.Diff("DELETE /devices/{id}", "responses.204", "absent", "present"));
    }

    private static JsonNode contract() {
        return YAMLMapper.builder().build().readTree(Path.of("contracts/openapi.yaml").toFile());
    }

    private Set<String> extractOperations(JsonNode doc) {
        Set<String> ops = new HashSet<>();
        for (Map.Entry<String, JsonNode> pathEntry : doc.path("paths").properties()) {
            String path = pathEntry.getKey();
            for (Map.Entry<String, JsonNode> methodEntry : pathEntry.getValue().properties()) {
                String method = methodEntry.getKey().toUpperCase();
                if (List.of("GET", "POST", "PUT", "PATCH", "DELETE").contains(method)) {
                    String opId = methodEntry.getValue().path("operationId").asString();
                    ops.add(method + " " + path + " -> " + opId);
                }
            }
        }
        return ops;
    }
}
