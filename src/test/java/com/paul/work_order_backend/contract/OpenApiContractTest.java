package com.paul.work_order_backend.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

class OpenApiContractTest {

    private static final Set<String> EXPECTED_OPERATIONS = Set.of(
            "POST /auth/login -> login",
            "POST /auth/logout -> logout",
            "GET /users -> listUsers",
            "POST /users -> createUser",
            "POST /devices -> registerDevice",
            "GET /users/{id}/devices -> listDevices",
            "DELETE /devices/{id} -> removeDevice",
            "POST /devices/{id}/test-push -> testPush",
            "GET /users/{id}/history -> getFtHistory",
            "POST /tickets -> createTicket",
            "GET /tickets -> listTickets",
            "GET /tickets/{id} -> getTicket",
            "POST /tickets/{id}/assign -> assign",
            "POST /tickets/{id}/reject -> reject",
            "POST /tickets/{id}/accept -> accept",
            "POST /tickets/{id}/pause -> pause",
            "POST /tickets/{id}/resume -> resume",
            "POST /tickets/{id}/evidence-upload-urls -> issueUploadUrls",
            "POST /tickets/{id}/complete -> complete",
            "POST /tickets/{id}/approve -> approve",
            "POST /alarms -> receiveAlarm",
            "GET /dashboard/summary -> getSummary",
            "GET /schedules -> listSchedules",
            "POST /schedules -> createSchedule",
            "PATCH /schedules/{id} -> patchSchedule",
            "POST /schedules/{id}/run-now -> runScheduleNow"
    );

    @Test
    void openApiContractShouldHave26ExactOperationsAndZeroBrokenRefs() throws Exception {
        YAMLMapper yamlMapper = YAMLMapper.builder().build();
        JsonNode doc = yamlMapper.readTree(Path.of("contracts/openapi.yaml").toFile());

        assertThat(doc.path("openapi").asString()).isEqualTo("3.0.3");
        assertThat(doc.path("info").path("version").asString()).isEqualTo("1.1.1");

        // Global bearer security & public A01
        assertThat(doc.path("security").get(0).has("bearerAuth")).isTrue();
        assertThat(doc.path("paths").path("/auth/login").path("post").path("security").size()).isZero();

        // Collect all (method, path, operationId)
        Set<String> actual = new HashSet<>();
        JsonNode paths = doc.path("paths");
        for (Map.Entry<String, JsonNode> pathEntry : paths.properties()) {
            String path = pathEntry.getKey();
            for (Map.Entry<String, JsonNode> methodEntry : pathEntry.getValue().properties()) {
                String method = methodEntry.getKey().toUpperCase();
                if (List.of("GET", "POST", "PUT", "PATCH", "DELETE").contains(method)) {
                    String opId = methodEntry.getValue().path("operationId").asString();
                    actual.add(method + " " + path + " -> " + opId);
                }
            }
        }
        assertThat(actual).containsExactlyInAnyOrderElementsOf(EXPECTED_OPERATIONS);

        // Verify all $ref targets resolve
        verifyRefs(doc, doc);

        // Verify T03 has no pagination query params
        JsonNode t03Params = paths.path("/tickets/{id}").path("get").path("parameters");
        for (JsonNode p : t03Params) {
            String ref = p.path("$ref").asString("");
            String name = p.path("name").asString("");
            assertThat(ref).doesNotContain("PageParam").doesNotContain("SizeParam");
            assertThat(name).isNotIn("page", "size", "sort");
        }

        // Verify T05 response oneOf & T11 request oneOf
        JsonNode t05Schema = paths.path("/tickets/{id}/reject").path("post")
                .path("responses").path("200").path("content").path("application/json").path("schema");
        assertThat(t05Schema.path("oneOf").size()).isEqualTo(2);

        JsonNode approveReq = doc.path("components").path("schemas").path("ApproveRequest");
        assertThat(approveReq.path("oneOf").size()).isEqualTo(2);
    }

    @Test
    void allContractFixturesShouldParseAsValidJson() throws Exception {
        ObjectMapper jsonMapper = new ObjectMapper();
        try (Stream<Path> stream = Files.walk(Path.of("contracts/fixtures"))) {
            List<Path> jsonFiles = stream.filter(p -> p.toString().endsWith(".json")).toList();
            assertThat(jsonFiles).hasSizeGreaterThanOrEqualTo(6);
            for (Path file : jsonFiles) {
                JsonNode parsed = jsonMapper.readTree(file.toFile());
                assertThat(parsed.isObject()).isTrue();
            }
        }
    }

    private void verifyRefs(JsonNode root, JsonNode node) {
        if (node.isObject()) {
            if (node.has("$ref")) {
                String ref = node.get("$ref").asString();
                assertThat(ref).startsWith("#/");
                JsonNode cur = root;
                for (String segment : ref.substring(2).split("/")) {
                    assertThat(cur.has(segment))
                            .as("Broken $ref target: %s (missing segment %s)", ref, segment)
                            .isTrue();
                    cur = cur.get(segment);
                }
            }
            for (Map.Entry<String, JsonNode> entry : node.properties()) {
                verifyRefs(root, entry.getValue());
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                verifyRefs(root, child);
            }
        }
    }
}
