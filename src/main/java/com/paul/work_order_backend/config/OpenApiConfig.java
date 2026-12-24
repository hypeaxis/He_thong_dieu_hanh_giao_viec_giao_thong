package com.paul.work_order_backend.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI woOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("WO Demo Backend API")
                        .version("1.1.1")
                        .description("API Contract v1.1.1 cho hệ thống giao việc và cảnh báo (WO Backend)."))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }

    /** OpenAPI 3.0 accepts null for an enum only when the list itself contains null; no annotation can write that. */
    @Bean
    @SuppressWarnings({"rawtypes", "unchecked"})
    public OpenApiCustomizer nullInNullableEnums() {
        return api -> api.getComponents().getSchemas().values().stream()
                .filter(schema -> schema.getProperties() != null)
                .flatMap(schema -> ((Map<String, Schema>) schema.getProperties()).values().stream())
                .filter(p -> Boolean.TRUE.equals(p.getNullable()) && p.getEnum() != null && !p.getEnum().contains(null))
                .forEach(p -> p.getEnum().add(null));
    }
}
