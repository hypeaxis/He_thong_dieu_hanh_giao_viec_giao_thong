package com.paul.work_order_backend.security;

import com.paul.work_order_backend.config.AppProperties;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtFilter,
            SecurityErrorHandlers errorHandlers,
            @Value("${springdoc.api-docs.enabled:false}") boolean docsEnabled
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(errorHandlers)
                        .accessDeniedHandler(errorHandlers))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/auth/login").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/actuator/health").permitAll();
                    if (docsEnabled) {
                        auth.requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    }
                    // Auth & Identity
                    auth.requestMatchers(HttpMethod.POST, "/auth/logout").authenticated();
                    auth.requestMatchers(HttpMethod.GET, "/users").hasAnyRole("ADMIN", "CD");
                    auth.requestMatchers(HttpMethod.POST, "/users").hasRole("ADMIN");
                    auth.requestMatchers(HttpMethod.GET, "/users/*/history").hasAnyRole("ADMIN", "CD");
                    // Devices
                    auth.requestMatchers(HttpMethod.POST, "/devices").hasRole("FT");
                    auth.requestMatchers(HttpMethod.GET, "/users/*/devices").hasRole("ADMIN");
                    auth.requestMatchers(HttpMethod.DELETE, "/devices/*").hasRole("ADMIN");
                    auth.requestMatchers(HttpMethod.POST, "/devices/*/test-push").hasRole("ADMIN");
                    // Tickets
                    auth.requestMatchers(HttpMethod.POST, "/tickets").hasRole("CD");
                    auth.requestMatchers(HttpMethod.GET, "/tickets", "/tickets/*").hasAnyRole("ADMIN", "CD", "FT");
                    auth.requestMatchers(HttpMethod.POST, "/tickets/*/assign", "/tickets/*/approve").hasRole("CD");
                    auth.requestMatchers(HttpMethod.POST, "/tickets/*/reject").hasAnyRole("CD", "FT");
                    auth.requestMatchers(HttpMethod.POST,
                            "/tickets/*/accept",
                            "/tickets/*/pause",
                            "/tickets/*/resume",
                            "/tickets/*/evidence-upload-urls",
                            "/tickets/*/complete").hasRole("FT");
                    // Alarms, Dashboard, Schedules
                    auth.requestMatchers(HttpMethod.POST, "/alarms").hasAnyRole("ADMIN", "CD");
                    auth.requestMatchers(HttpMethod.GET, "/dashboard/summary").hasAnyRole("ADMIN", "CD");
                    auth.requestMatchers("/schedules", "/schedules/**").hasRole("ADMIN");
                    auth.anyRequest().authenticated();
                })
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(AppProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = properties.getCors().getAllowedOrigins().stream()
                .filter(o -> o != null && !o.isBlank())
                .map(String::trim)
                .toList();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key"));
        config.setExposedHeaders(List.of("X-Trace-Id"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
