package com.paul.work_order_backend.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import tools.jackson.databind.JsonNode;

/**
 * Compares two OpenAPI 3.0 documents by meaning. $ref is followed to the real schema, so component names do not matter.
 *
 * <p>Treated as the same thing, because the meaning does not change: order; description, summary, tags, title,
 * examples; a keyword set to its own default (nullable false, minLength 0, minItems 0, additionalProperties true, ...);
 * 1 and 1.0; an integer without format and int32. Every other keyword is compared, also one this class has never seen.
 */
final class OpenApiDiff {

    record Diff(String api, String location, String contract, String runtime) {
        @Override
        public String toString() {
            return api + " | " + location + " | contract=" + contract + " | runtime=" + runtime;
        }
    }

    private static final String NONE = "(none)";
    private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete", "head", "options", "trace");
    private static final Set<String> TEXT = Set.of("description", "summary", "tags", "title", "example", "examples", "externalDocs");
    private static final Map<String, String> DEFAULTS = Map.of("nullable", "false", "minLength", "0", "minItems", "0",
            "minProperties", "0", "uniqueItems", "false", "readOnly", "false", "writeOnly", "false",
            "exclusiveMinimum", "false", "exclusiveMaximum", "false", "deprecated", "false");

    private final JsonNode contract;
    private final JsonNode runtime;
    private final List<Diff> diffs = new ArrayList<>();
    private String api;

    private OpenApiDiff(JsonNode contract, JsonNode runtime) {
        this.contract = contract;
        this.runtime = runtime;
    }

    static List<Diff> compare(JsonNode contract, JsonNode runtime) {
        OpenApiDiff d = new OpenApiDiff(contract, runtime);
        Map<String, JsonNode> left = operations(contract);
        Map<String, JsonNode> right = operations(runtime);
        for (String key : union(left.keySet(), right.keySet())) {
            d.api = key;
            if (d.bothPresent("operation", left.get(key), right.get(key))) {
                d.operation(left.get(key), right.get(key));
            }
        }
        return d.diffs;
    }

    /** "METHOD /path" to operation. Parameters declared on the path are not used by either document and are rejected. */
    static Map<String, JsonNode> operations(JsonNode doc) {
        Map<String, JsonNode> out = new TreeMap<>();
        doc.path("paths").properties().forEach(path -> path.getValue().properties().forEach(op -> {
            if (!METHODS.contains(op.getKey())) {
                throw new IllegalStateException("Path-level key not supported: " + path.getKey() + " " + op.getKey());
            }
            out.put(op.getKey().toUpperCase(Locale.ROOT) + " " + path.getKey(), op.getValue());
        }));
        return out;
    }

    /** OpenAPI 3.0: every keyword next to $ref is ignored. */
    static JsonNode resolve(JsonNode doc, JsonNode node) {
        JsonNode cur = node;
        while (cur != null && cur.has("$ref")) {
            JsonNode target = doc;
            for (String part : cur.path("$ref").asString().substring(2).split("/")) {
                target = target.path(part.replace("~1", "/").replace("~0", "~"));
            }
            if (target.isMissingNode()) {
                throw new IllegalStateException("Broken reference " + cur.path("$ref").asString());
            }
            cur = target;
        }
        return cur;
    }

    // ------------------------------------------------------------------ operation

    private void operation(JsonNode c, JsonNode r) {
        Set<String> known = Set.of("operationId", "parameters", "requestBody", "responses", "security");
        value("operationId", c.path("operationId").asString(NONE), r.path("operationId").asString(NONE));
        value("security", security(contract, c), security(runtime, r));
        parameters(byLocationAndName(contract, c), byLocationAndName(runtime, r));
        requestBody(resolve(contract, c.get("requestBody")), resolve(runtime, r.get("requestBody")));
        Map<String, JsonNode> left = resolved(contract, c.path("responses"));
        Map<String, JsonNode> right = resolved(runtime, r.path("responses"));
        for (String status : union(left.keySet(), right.keySet())) {
            String at = "responses." + status;
            if (bothPresent(at, left.get(status), right.get(status))) {
                content(at, left.get(status), right.get(status));
                otherKeywords(at, left.get(status), right.get(status), Set.of("content"));
            }
        }
        otherKeywords("operation", c, r, known);
    }

    private void parameters(Map<String, JsonNode> left, Map<String, JsonNode> right) {
        for (String key : union(left.keySet(), right.keySet())) {
            String at = "parameters." + key;
            JsonNode c = left.get(key);
            JsonNode r = right.get(key);
            if (bothPresent(at, c, r)) {
                value(at + ".required", c.path("required").asString("false"), r.path("required").asString("false"));
                schema(at, c.path("schema"), r.path("schema"));
                otherKeywords(at, c, r, Set.of("name", "in", "required", "schema"));
            }
        }
    }

    private void requestBody(JsonNode c, JsonNode r) {
        if ((c == null && r == null) || !bothPresent("requestBody", c, r)) {
            return;
        }
        value("requestBody.required", c.path("required").asString("false"), r.path("required").asString("false"));
        content("requestBody", c, r);
        otherKeywords("requestBody", c, r, Set.of("required", "content"));
    }

    private void content(String at, JsonNode c, JsonNode r) {
        Map<String, JsonNode> left = members(c.path("content"));
        Map<String, JsonNode> right = members(r.path("content"));
        if (left.size() == 1 && right.size() == 1) {
            // One body on each side: a wrong media type must not hide what is wrong inside
            value(at + ".mediaType", left.keySet().toString(), right.keySet().toString());
            schema(at + ".body", left.values().iterator().next().path("schema"),
                    right.values().iterator().next().path("schema"));
            return;
        }
        for (String media : union(left.keySet(), right.keySet())) {
            if (bothPresent(at + "." + media, left.get(media), right.get(media))) {
                schema(at + "." + media, left.get(media).path("schema"), right.get(media).path("schema"));
            }
        }
    }

    private static String security(JsonNode doc, JsonNode op) {
        JsonNode effective = op.has("security") ? op.path("security") : doc.path("security");
        Set<String> alternatives = new TreeSet<>();
        for (JsonNode alternative : effective) {
            Set<String> all = new TreeSet<>();
            alternative.properties().forEach(s -> {
                JsonNode scheme = resolve(doc, doc.path("components").path("securitySchemes").path(s.getKey()));
                all.add(scheme.path("type").asString(NONE) + "/" + scheme.path("scheme").asString(NONE) + "/"
                        + scheme.path("bearerFormat").asString(NONE) + s.getValue());
            });
            alternatives.add(all.toString());
        }
        return alternatives.isEmpty() ? "public" : alternatives.toString();
    }

    private static Map<String, JsonNode> byLocationAndName(JsonNode doc, JsonNode op) {
        Map<String, JsonNode> out = new TreeMap<>();
        for (JsonNode raw : op.path("parameters")) {
            JsonNode p = resolve(doc, raw);
            out.put(p.path("in").asString() + ":" + p.path("name").asString(), p);
        }
        return out;
    }

    // ------------------------------------------------------------------ schema

    private void schema(String at, JsonNode rawContract, JsonNode rawRuntime) {
        JsonNode c = resolve(contract, rawContract);
        JsonNode r = resolve(runtime, rawRuntime);
        Set<String> structure = Set.of("properties", "required", "items", "oneOf", "anyOf", "allOf", "additionalProperties", "enum");
        otherKeywords(at, c, r, structure);
        value(at + ".required", names(c.path("required")), names(r.path("required")));
        value(at + ".enum", names(c.path("enum")), names(r.path("enum")));

        Map<String, JsonNode> left = members(c.path("properties"));
        Map<String, JsonNode> right = members(r.path("properties"));
        for (String name : union(left.keySet(), right.keySet())) {
            if (bothPresent(at + "." + name, left.get(name), right.get(name))) {
                schema(at + "." + name, left.get(name), right.get(name));
            }
        }
        if ((c.has("items") || r.has("items")) && bothPresent(at + "[]", c.get("items"), r.get("items"))) {
            schema(at + "[]", c.get("items"), r.get("items"));
        }
        JsonNode leftExtra = c.path("additionalProperties");
        JsonNode rightExtra = r.path("additionalProperties");
        if (leftExtra.isObject() && rightExtra.isObject()) {
            schema(at + ".additionalProperties", leftExtra, rightExtra);
        } else {
            value(at + ".additionalProperties", extra(leftExtra), extra(rightExtra));
        }
        for (String keyword : List.of("oneOf", "anyOf", "allOf")) {
            alternatives(at + "." + keyword, c.path(keyword), r.path(keyword));
        }
    }

    /** Order is free: each contract alternative is paired with the runtime alternative that differs least. */
    private void alternatives(String at, JsonNode c, JsonNode r) {
        value(at + ".size", String.valueOf(c.size()), String.valueOf(r.size()));
        if (c.size() != r.size()) {
            return;
        }
        List<JsonNode> left = new ArrayList<>();
        c.forEach(left::add);
        List<JsonNode> right = new ArrayList<>();
        r.forEach(right::add);
        for (int i = 0; i < left.size(); i++) {
            List<Diff> best = null;
            JsonNode bestNode = null;
            for (JsonNode candidate : right) {
                OpenApiDiff trial = new OpenApiDiff(contract, runtime);
                trial.api = api;
                trial.schema(at + "[" + i + "]", left.get(i), candidate);
                if (best == null || trial.diffs.size() < best.size()) {
                    best = trial.diffs;
                    bestNode = candidate;
                }
            }
            right.remove(bestNode);
            diffs.addAll(best);
        }
    }

    private static String extra(JsonNode node) {
        return node.isMissingNode() || node.asString("").equals("true") ? "allowed" : node.isObject() ? "schema" : node.asString();
    }

    // ------------------------------------------------------------------ plain values

    private void otherKeywords(String at, JsonNode c, JsonNode r, Set<String> handledElsewhere) {
        Map<String, JsonNode> left = members(c);
        Map<String, JsonNode> right = members(r);
        for (String key : union(left.keySet(), right.keySet())) {
            if (!handledElsewhere.contains(key) && !TEXT.contains(key) && !key.startsWith("x-") && !key.equals("$ref")) {
                value(at + "." + key, keyword(key, c), keyword(key, r));
            }
        }
    }

    private static String keyword(String key, JsonNode owner) {
        JsonNode v = owner.path(key);
        if (v.isMissingNode() || v.isNull()) {
            return DEFAULTS.getOrDefault(key, NONE);
        }
        if (key.equals("format") && v.asString().equals("int32")) {
            return NONE;
        }
        return v.isNumber() ? v.decimalValue().stripTrailingZeros().toPlainString() : v.isValueNode() ? v.asString() : v.toString();
    }

    private static String names(JsonNode array) {
        Set<String> out = new TreeSet<>();
        array.forEach(n -> out.add(n.isNull() ? "null" : "'" + n.asString() + "'"));
        return out.toString();
    }

    private void value(String at, String c, String r) {
        if (!c.equals(r)) {
            diffs.add(new Diff(api, at, c, r));
        }
    }

    private boolean bothPresent(String at, JsonNode c, JsonNode r) {
        if (c != null && r != null) {
            return true;
        }
        diffs.add(new Diff(api, at, c == null ? "absent" : "present", r == null ? "absent" : "present"));
        return false;
    }

    private static Map<String, JsonNode> members(JsonNode node) {
        Map<String, JsonNode> out = new TreeMap<>();
        node.properties().forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    private static Map<String, JsonNode> resolved(JsonNode doc, JsonNode node) {
        Map<String, JsonNode> out = members(node);
        out.replaceAll((k, v) -> resolve(doc, v));
        return out;
    }

    private static Set<String> union(Set<String> a, Set<String> b) {
        Set<String> out = new TreeSet<>(a);
        out.addAll(b);
        return out;
    }
}
