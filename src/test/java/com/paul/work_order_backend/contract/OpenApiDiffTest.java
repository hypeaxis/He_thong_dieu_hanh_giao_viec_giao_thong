package com.paul.work_order_backend.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** The comparison tool itself: it must see every kind of change, and stay silent when only the writing differs. */
class OpenApiDiffTest {

    private static final String HEAD = """
            openapi: 3.0.3
            security: [{bearerAuth: []}]
            paths:
              /a/{id}:
                post:
                  operationId: doA
                  parameters:
                    - {name: id, in: path, required: true, schema: {type: integer, format: int64, minimum: 1}}
                    - {name: size, in: query, schema: {type: integer, maximum: 100, default: 20}}
                  requestBody:
                    required: true
                    content: {application/json: {schema: {$ref: '#/components/schemas/In'}}}
                  responses:
                    '201': {description: ok, content: {application/json: {schema: {$ref: '#/components/schemas/Out'}}}}
                    '503': {description: busy}
            components:
              securitySchemes: {bearerAuth: {type: http, scheme: bearer}}
              schemas:
                Out: {oneOf: [{$ref: '#/components/schemas/X'}, {$ref: '#/components/schemas/Y'}]}
                X: {type: object, required: [x], properties: {x: {type: string}}}
                Y: {type: object, required: [y], properties: {y: {type: array, maxItems: 5, items: {type: string}}}}
                In:
                  type: object
                  required: [name, kind]
                  additionalProperties: false
                  properties:
                    name: {type: string, minLength: 1, maxLength: 9, nullable: true}
                    kind: {type: string, enum: [ok, not_ok]}
            """;

    static List<Arguments> changes() {
        return List.of(
                Arguments.of("operationId: doA", "operationId: doB", "operationId"),
                Arguments.of("post:", "put:", "operation"),
                Arguments.of("'503'", "'500'", "responses.503"),
                Arguments.of("operationId: doA", "operationId: doA\n      security: []", "security"),
                Arguments.of("name: size, in: query", "name: size, in: header", "parameters.query:size"),
                Arguments.of("name: size, in: query", "name: size, in: query, required: true", "parameters.query:size.required"),
                Arguments.of("maximum: 100", "maximum: 101", "parameters.query:size.maximum"),
                Arguments.of("default: 20", "default: 10", "parameters.query:size.default"),
                Arguments.of("format: int64", "format: int32", "parameters.path:id.format"),
                Arguments.of("requestBody:\n        required: true", "requestBody:\n        required: false", "requestBody.required"),
                Arguments.of("content: {application/json: {schema: {$ref: '#/components/schemas/In'}}}",
                        "content: {'*/*': {schema: {$ref: '#/components/schemas/In'}}}", "requestBody.mediaType"),
                Arguments.of("required: [name, kind]", "required: [name]", "requestBody.body.required"),
                Arguments.of("additionalProperties: false", "additionalProperties: true", "requestBody.body.additionalProperties"),
                Arguments.of("minLength: 1", "minLength: 2", "requestBody.body.name.minLength"),
                Arguments.of("maxLength: 9", "maxLength: 8", "requestBody.body.name.maxLength"),
                Arguments.of(", nullable: true", "", "requestBody.body.name.nullable"),
                Arguments.of("[ok, not_ok]", "[ok]", "requestBody.body.kind.enum"),
                Arguments.of("maxItems: 5, items: {type: string}", "maxItems: 5, items: {type: integer}",
                        "responses.201.body.oneOf[1].y[].type"),
                Arguments.of("maxItems: 5", "maxItems: 6", "responses.201.body.oneOf[1].y.maxItems"),
                Arguments.of(", {$ref: '#/components/schemas/Y'}]", "]", "responses.201.body.oneOf.size"));
    }

    @ParameterizedTest(name = "{2}")
    @MethodSource("changes")
    void everyKindOfChangeIsReportedWithItsPlace(String from, String to, String location) {
        assertThat(HEAD).contains(from);
        List<OpenApiDiff.Diff> diffs = OpenApiDiff.compare(yaml(HEAD), yaml(HEAD.replace(from, to)));
        assertThat(diffs).extracting(OpenApiDiff.Diff::location).contains(location);
        assertThat(diffs).allSatisfy(d -> assertThat(d.contract()).isNotEqualTo(d.runtime()));
    }

    @Test
    void writingDifferencesAreNotReported() {
        String same = HEAD
                .replace("[ok, not_ok]", "[not_ok, ok], description: chosen by CD")
                .replace("required: [name, kind]", "required: [kind, name]")
                .replace("schemas/In'", "schemas/InputDto'").replace("    In:", "    InputDto:")
                .replace("[{$ref: '#/components/schemas/X'}, {$ref: '#/components/schemas/Y'}]",
                        "[{$ref: '#/components/schemas/Y'}, {$ref: '#/components/schemas/X'}]")
                .replace("schema: {type: integer, maximum: 100", "required: false, schema: {type: integer, format: int32, maximum: 100.0")
                .replace("x: {type: string}", "x: {type: string, minLength: 0, nullable: false}");
        assertThat(same).isNotEqualTo(HEAD);
        assertThat(OpenApiDiff.compare(yaml(HEAD), yaml(same))).isEmpty();
    }

    @Test
    void keywordsNextToAReferenceAreIgnoredAsOpenApi30Requires() {
        String sibling = HEAD.replace("{$ref: '#/components/schemas/In'}", "{$ref: '#/components/schemas/In', nullable: true}");
        assertThat(OpenApiDiff.compare(yaml(HEAD), yaml(sibling))).isEmpty();
    }

    @Test
    void theContractEqualsItselfAndHas26Apis() throws Exception {
        String text = Files.readString(Path.of("contracts/openapi.yaml"));
        assertThat(OpenApiDiff.compare(yaml(text), yaml(text))).isEmpty();
        assertThat(OpenApiDiff.operations(yaml(text))).hasSize(26);
    }

    private static JsonNode yaml(String text) {
        return YAMLMapper.builder().build().readTree(text);
    }
}
