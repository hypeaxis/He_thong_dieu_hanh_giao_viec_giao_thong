package com.paul.work_order_backend.infra;

import static org.assertj.core.api.Assertions.assertThat;

import com.paul.work_order_backend.config.AppProperties;
import com.paul.work_order_backend.config.DemoDataSeeder;
import com.paul.work_order_backend.support.BaseIntegrationIT;
import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

class OracleMigrationIT extends BaseIntegrationIT {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private AppProperties properties;

    @Autowired
    private DemoDataSeeder seeder;

    @Test
    void q02_shouldHaveSevenBusinessTablesSeedDataIdempotentAndInfraHealthy() throws Exception {
        // 1. Verify schema is WO_IT and 7 business tables exist
        String schema = jdbcTemplate.queryForObject(
                "SELECT SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') FROM dual", String.class);
        assertThat(schema).isEqualToIgnoringCase("WO_IT");

        List<String> tables = jdbcTemplate.queryForList(
                "SELECT table_name FROM user_tables WHERE table_name <> 'flyway_schema_history' ORDER BY table_name",
                String.class);
        assertThat(tables).containsExactly(
                "ALARMS", "APP_USERS", "SCHEDULES", "USER_DEVICES", "WORK_ORDERS", "WO_EVENTS", "WO_EVIDENCES");

        // 2. Verify seed users (4) and default schedule (1), then re-run seeder to confirm idempotency
        Integer usersBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_users WHERE username IN ('admin.demo','cd.demo','ft.a','ft.b')",
                Integer.class);
        assertThat(usersBefore).isEqualTo(4);

        Integer schBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schedules WHERE title = ?", Integer.class, DemoDataSeeder.SEED_SCHEDULE_TITLE);
        assertThat(schBefore).isEqualTo(1);

        seeder.run(new DefaultApplicationArguments());

        Integer usersAfter = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM app_users WHERE username IN ('admin.demo','cd.demo','ft.a','ft.b')",
                Integer.class);
        Integer schAfter = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM schedules WHERE title = ?", Integer.class, DemoDataSeeder.SEED_SCHEDULE_TITLE);
        assertThat(usersAfter).isEqualTo(4);
        assertThat(schAfter).isEqualTo(1);

        // 3. Verify Redis PING
        String pong = redisTemplate.getConnectionFactory().getConnection().ping();
        assertThat(pong).isEqualToIgnoringCase("PONG");

        // 4. Verify MinIO private bucket wo-it exists
        MinioClient minio = MinioClient.builder()
                .endpoint(properties.getStorage().getEndpoint())
                .region(properties.getStorage().getRegion())
                .credentials(properties.getStorage().getAccessKey(), properties.getStorage().getSecretKey())
                .build();
        assertThat(minio.bucketExists(BucketExistsArgs.builder().bucket(properties.getStorage().getBucket()).build()))
                .isTrue();
    }
}
