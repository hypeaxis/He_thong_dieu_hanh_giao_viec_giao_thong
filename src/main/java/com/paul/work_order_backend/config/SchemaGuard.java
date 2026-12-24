package com.paul.work_order_backend.config;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class SchemaGuard implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;
    private final String requiredSchema;

    public SchemaGuard(
            JdbcTemplate jdbcTemplate,
            @Value("${app.it.require-schema:}") String requiredSchema
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.requiredSchema = requiredSchema;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (requiredSchema == null || requiredSchema.isBlank()) {
            return;
        }
        String current = jdbcTemplate.queryForObject(
                "SELECT SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') FROM dual", String.class);
        if (current == null || !current.toUpperCase(Locale.ROOT).equals(requiredSchema.toUpperCase(Locale.ROOT))) {
            throw new IllegalStateException(
                    "Refusing to run integration test profile against schema '" + current
                            + "'; expected '" + requiredSchema + "'");
        }
    }
}
