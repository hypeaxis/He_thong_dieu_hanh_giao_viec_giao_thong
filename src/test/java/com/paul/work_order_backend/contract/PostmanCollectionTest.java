package com.paul.work_order_backend.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/** What docs/wo-be/13-POSTMAN-FLOWS.md asks of the exported files. The run itself needs a server and is not part of the build. */
class PostmanCollectionTest {

    private static final Path DIR = Path.of("contracts/postman");
    private static final Pattern VARIABLE = Pattern.compile("\\{\\{(\\w+)}}");

    private final JsonNode collection = read("WO-Backend.postman_collection.json");
    private final JsonNode environment = read("WO-Local.postman_environment.json");
    private final List<JsonNode> requests = new ArrayList<>();
    private final Map<String, String> values = new HashMap<>();

    PostmanCollectionTest() {
        collect(collection.path("item"));
        environment.path("values").forEach(v -> values.put(v.path("key").asString(), v.path("value").asString("")));
    }

    @Test
    void theTenFoldersAreInOrder() {
        List<String> numbers = new ArrayList<>();
        collection.path("item").forEach(folder -> {
            numbers.add(folder.path("name").asString().substring(0, 2));
            assertThat(folder.path("item").size()).as(folder.path("name").asString()).isPositive();
        });
        assertThat(numbers).containsExactly("00", "01", "02", "03", "04", "05", "06", "07", "08", "09");
    }

    @Test
    void all26ApisAreCalled() {
        JsonNode contract = YAMLMapper.builder().build().readTree(Path.of("contracts/openapi.yaml").toFile());
        Set<String> called = new TreeSet<>();
        for (JsonNode r : requests) {
            String url = url(r);
            if (url.startsWith("{{baseUrl}}")) {
                called.add(r.path("request").path("method").asString() + " "
                        + url.substring("{{baseUrl}}".length()).replaceAll("\\?.*", "").replaceAll("\\{\\{\\w+}}", "{id}"));
            }
        }
        assertThat(called).containsExactlyInAnyOrderElementsOf(OpenApiDiff.operations(contract).keySet());
    }

    @Test
    void everyRequestChecksItsStatus() {
        for (JsonNode r : requests) {
            assertThat(script(r, "test")).as(r.path("name").asString()).contains("pm.response.to.have.status(").contains("pm.test(");
        }
    }

    @Test
    void imagesGoToTheStoreAsAFileAndWithoutTheToken() throws Exception {
        List<JsonNode> store = requests.stream().filter(r -> !url(r).startsWith("{{baseUrl}}")).toList();
        assertThat(store).extracting(PostmanCollectionTest::url).containsOnly("{{putUrl}}", "{{getUrl}}");
        for (JsonNode r : store) {
            JsonNode request = r.path("request");
            assertThat(request.path("auth").path("type").asString()).as(r.path("name").asString()).isEqualTo("noauth");
            assertThat(request.path("header").toString()).doesNotContainIgnoringCase("authorization");
            if (request.path("method").asString().equals("PUT")) {
                assertThat(request.path("body").path("mode").asString()).isEqualTo("file");
                assertThat(request.path("header").toString()).contains("Content-Type");
                byte[] sent = Files.readAllBytes(DIR.resolve(request.path("body").path("file").path("src").asString()));
                assertThat(values.get("fileSize")).isEqualTo("" + sent.length);
                assertThat(values.get("fileSha256")).isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(sent)));
            }
        }
        assertThat(store).filteredOn(r -> r.path("request").path("method").asString().equals("PUT")).as("folders 01 and 09").hasSize(3);
    }

    @Test
    void theFilesHoldNoSecretAndNoFixedDate() throws Exception {
        for (String name : List.of("WO-Backend.postman_collection.json", "WO-Local.postman_environment.json")) {
            String text = Files.readString(DIR.resolve(name));
            assertThat(text).as(name).doesNotContainPattern("eyJ[A-Za-z0-9_-]{10,}").doesNotContain("X-Amz-")
                    .doesNotContainPattern("20\\d\\d-\\d\\d-\\d\\d").doesNotContainPattern("BE-20\\d{6}");
        }
        for (JsonNode v : environment.path("values")) {
            String key = v.path("key").asString();
            if (!Set.of("baseUrl", "fileSize", "fileSha256").contains(key)) {
                assertThat(v.path("value").asString("")).as(key).isEmpty();
            }
        }
    }

    @Test
    void everyVariableIsInTheTemplate() {
        Matcher used = VARIABLE.matcher(collection.toString());
        Set<String> names = new TreeSet<>();
        while (used.find()) {
            names.add(used.group(1));
        }
        assertThat(values.keySet()).containsAll(names);
    }

    private void collect(JsonNode items) {
        for (JsonNode item : items) {
            if (item.has("request")) {
                requests.add(item);
            }
            collect(item.path("item"));
        }
    }

    private static String url(JsonNode item) {
        JsonNode url = item.path("request").path("url");
        return url.isString() ? url.asString() : url.path("raw").asString();
    }

    private static String script(JsonNode item, String listen) {
        StringBuilder text = new StringBuilder();
        for (JsonNode event : item.path("event")) {
            if (event.path("listen").asString().equals(listen)) {
                event.path("script").path("exec").forEach(line -> text.append(line.asString()).append('\n'));
            }
        }
        return text.toString();
    }

    private static JsonNode read(String name) {
        return new ObjectMapper().readTree(DIR.resolve(name).toFile());
    }
}
