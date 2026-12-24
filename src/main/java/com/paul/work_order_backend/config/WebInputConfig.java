package com.paul.work_order_backend.config;

import com.paul.work_order_backend.common.PathIdAndKeyInterceptor;
import com.paul.work_order_backend.common.UnknownQueryParamInterceptor;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverters;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.deser.std.StdScalarDeserializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.type.LogicalType;

/** HTTP input strictness required by 04-API-CONTRACT: JSON only, no type coercion, no unknown query. */
@Configuration
public class WebInputConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new UnknownQueryParamInterceptor());
        registry.addInterceptor(new PathIdAndKeyInterceptor());
    }

    /** jackson-dataformat-xml arrives through firebase-admin and would make every API speak XML too. */
    @Override
    public void configureMessageConverters(HttpMessageConverters.ServerBuilder builder) {
        builder.configureMessageConvertersList(converters -> converters.removeIf(c ->
                c.getSupportedMediaTypes().stream().anyMatch(MediaType.APPLICATION_XML::equalsTypeAndSubtype)));
    }

    @Bean
    JsonMapperBuilderCustomizer rejectScalarTypeMismatch() {
        return builder -> builder
                .enable(EnumFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
                .addModule(new SimpleModule().addDeserializer(OffsetDateTime.class, new IsoOffsetDateTimeDeserializer()))
                .withCoercionConfig(LogicalType.Textual, c -> c
                        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
    }

    /** ISO 8601 with an offset, returned in UTC. Jackson's own reader also takes numbers and digit strings as epoch seconds. */
    private static final class IsoOffsetDateTimeDeserializer extends StdScalarDeserializer<OffsetDateTime> {

        IsoOffsetDateTimeDeserializer() {
            super(OffsetDateTime.class);
        }

        @Override
        public OffsetDateTime deserialize(JsonParser p, DeserializationContext ctxt) {
            if (!p.hasToken(JsonToken.VALUE_STRING)) {
                return (OffsetDateTime) ctxt.handleUnexpectedToken(OffsetDateTime.class, p);
            }
            String text = p.getString();
            try {
                OffsetDateTime utc = OffsetDateTime.parse(text).withOffsetSameInstant(ZoneOffset.UTC);
                // Checked after the shift: an offset can move 9999-12-31 into year 10000
                if (utc.getYear() <= 9999) {
                    return utc;
                }
            } catch (DateTimeException ignored) {
                // Refused below
            }
            return (OffsetDateTime) ctxt.handleWeirdStringValue(OffsetDateTime.class, text, "not ISO 8601 with an offset");
        }
    }
}
