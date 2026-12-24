package com.paul.work_order_backend.support;

import com.paul.work_order_backend.integration.push.PushGateway;
import com.paul.work_order_backend.integration.push.RecordingPushGateway;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
public abstract class BaseIntegrationIT {

    protected static final Map<String, String> ENV = loadLocalEnv();

    @LocalServerPort
    protected int port;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected PushGateway pushGateway;

    protected RestClient restClient;

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:oracle:thin:@//127.0.0.1:1521/FREEPDB1");
        registry.add("spring.datasource.username", () -> "WO_IT");
        registry.add("spring.datasource.password", () -> envOrFail("WO_IT_DB_PASSWORD"));
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> "6379");
        registry.add("spring.data.redis.database", () -> "1");
        registry.add("app.jwt.secret-base64", () -> envOrFail("JWT_SECRET_BASE64"));
        registry.add("app.storage.endpoint", () -> "http://127.0.0.1:9000");
        registry.add("app.storage.public-endpoint", () -> "http://127.0.0.1:9000");
        registry.add("app.storage.bucket", () -> "wo-it");
        registry.add("app.storage.region", () -> ENV.getOrDefault("MINIO_REGION", "us-east-1"));
        registry.add("app.storage.access-key", () -> envOrFail("MINIO_IT_ACCESS_KEY"));
        registry.add("app.storage.secret-key", () -> envOrFail("MINIO_IT_SECRET_KEY"));
        registry.add("app.push.provider", () -> "MOCK");
        registry.add("app.seed.admin-password", () -> envOrFail("SEED_ADMIN_PASSWORD"));
        registry.add("app.seed.cd-password", () -> envOrFail("SEED_CD_PASSWORD"));
        registry.add("app.seed.fta-password", () -> envOrFail("SEED_FTA_PASSWORD"));
        registry.add("app.seed.ftb-password", () -> envOrFail("SEED_FTB_PASSWORD"));
    }

    @BeforeEach
    void initClient() {
        this.restClient = RestClient.builder()
                .baseUrl("http://127.0.0.1:" + port)
                .build();
    }

    protected RecordingPushGateway recordingGateway() {
        return (RecordingPushGateway) pushGateway;
    }

    protected static String envOrFail(String key) {
        String sys = System.getenv(key);
        if (sys != null && !sys.isBlank()) {
            return sys;
        }
        String fileVal = ENV.get(key);
        if (fileVal != null && !fileVal.isBlank()) {
            return fileVal;
        }
        throw new IllegalStateException("Missing required test env key: " + key);
    }

    private static Map<String, String> loadLocalEnv() {
        Map<String, String> map = new HashMap<>();
        Path path = Path.of("infra/.env");
        if (Files.isRegularFile(path)) {
            try {
                for (String line : Files.readAllLines(path)) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                        continue;
                    }
                    int eq = trimmed.indexOf('=');
                    if (eq > 0) {
                        map.put(trimmed.substring(0, eq).trim(), trimmed.substring(eq + 1).trim());
                    }
                }
            } catch (IOException ex) {
                throw new IllegalStateException("Failed to read infra/.env for IT", ex);
            }
        }
        return map;
    }
}
