package com.paul.work_order_backend.contract;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

/** Checks a JSON value against a schema of the contract. A keyword it does not know is an error, never silently skipped. */
final class ContractSchema {

    private static final Set<String> KNOWN = Set.of("type", "format", "nullable", "enum", "required", "properties", "items",
            "additionalProperties", "oneOf", "minimum", "maximum", "minLength", "maxLength", "minItems", "maxItems", "pattern",
            "description", "example", "default");

    private final JsonNode doc;
    private final List<String> problems = new ArrayList<>();

    private ContractSchema(JsonNode doc) {
        this.doc = doc;
    }

    static List<String> problems(JsonNode doc, JsonNode schema, JsonNode value) {
        ContractSchema check = new ContractSchema(doc);
        check.value("$", schema, value);
        return check.problems;
    }

    private void value(String at, JsonNode raw, JsonNode v) {
        JsonNode s = OpenApiDiff.resolve(doc, raw);
        s.properties().forEach(e -> {
            if (!KNOWN.contains(e.getKey())) {
                throw new IllegalStateException("Schema keyword not supported by this check: " + e.getKey());
            }
        });
        if (s.has("oneOf")) {
            long matches = 0;
            for (JsonNode option : s.path("oneOf")) {
                matches += problems(doc, option, v).isEmpty() ? 1 : 0;
            }
            require(matches == 1, at, "matches " + matches + " oneOf options instead of 1");
            return;
        }
        if (s.has("enum")) {
            boolean listed = false;
            for (JsonNode allowed : s.path("enum")) {
                listed |= allowed.equals(v);
            }
            require(listed, at, v + " is not in " + s.path("enum"));
        }
        if (v.isNull()) {
            require(s.path("nullable").asBoolean(false), at, "is null");
            return;
        }
        switch (s.path("type").asString("")) {
            case "object" -> object(at, s, v);
            case "array" -> array(at, s, v);
            case "string" -> string(at, s, v);
            case "integer" -> integer(at, s, v);
            case "boolean" -> require(v.isBoolean(), at, "is not a boolean");
            default -> throw new IllegalStateException("Type not supported by this check at " + at + ": " + s);
        }
    }

    private void object(String at, JsonNode s, JsonNode v) {
        if (!require(v.isObject(), at, "is not an object")) {
            return;
        }
        s.path("required").forEach(name -> require(v.has(name.asString()), at + "." + name.asString(), "is missing"));
        JsonNode extra = s.path("additionalProperties");
        v.properties().forEach(e -> {
            String where = at + "." + e.getKey();
            if (s.path("properties").has(e.getKey())) {
                value(where, s.path("properties").path(e.getKey()), e.getValue());
            } else if (extra.isObject()) {
                value(where, extra, e.getValue());
            } else {
                require(!extra.isBoolean() || extra.asBoolean(), where, "is not in the contract");
            }
        });
    }

    private void array(String at, JsonNode s, JsonNode v) {
        if (!require(v.isArray(), at, "is not an array")) {
            return;
        }
        require(v.size() >= s.path("minItems").asInt(0) && v.size() <= s.path("maxItems").asInt(Integer.MAX_VALUE),
                at, "has " + v.size() + " items");
        for (int i = 0; i < v.size(); i++) {
            value(at + "[" + i + "]", s.path("items"), v.get(i));
        }
    }

    private void string(String at, JsonNode s, JsonNode v) {
        if (!require(v.isString(), at, "is not a string")) {
            return;
        }
        String text = v.asString();
        require(text.length() >= s.path("minLength").asInt(0) && text.length() <= s.path("maxLength").asInt(Integer.MAX_VALUE),
                at, "has length " + text.length());
        require(!s.has("pattern") || text.matches(s.path("pattern").asString()), at, "does not match the pattern");
        try {
            switch (s.path("format").asString("")) {
                case "" -> { }
                case "date-time" -> OffsetDateTime.parse(text);
                case "date" -> LocalDate.parse(text);
                case "uuid" -> UUID.fromString(text);
                default -> throw new IllegalStateException("Format not supported by this check: " + s.path("format"));
            }
        } catch (DateTimeParseException | IllegalArgumentException ex) {
            require(false, at, "is not a " + s.path("format").asString());
        }
    }

    private void integer(String at, JsonNode s, JsonNode v) {
        if (require(v.isIntegralNumber(), at, "is not an integer")) {
            require(!s.has("minimum") || v.asLong() >= s.path("minimum").asLong(), at, v + " is below the minimum");
            require(!s.has("maximum") || v.asLong() <= s.path("maximum").asLong(), at, v + " is above the maximum");
        }
    }

    private boolean require(boolean ok, String at, String problem) {
        if (!ok) {
            problems.add(at + " " + problem);
        }
        return ok;
    }
}
