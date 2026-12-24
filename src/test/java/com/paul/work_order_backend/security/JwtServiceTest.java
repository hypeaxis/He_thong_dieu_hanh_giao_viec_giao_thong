package com.paul.work_order_backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paul.work_order_backend.config.AppProperties;
import com.paul.work_order_backend.entity.UserRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String VALID_SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes());

    @Test
    void shouldFailFastWhenSecretMissingOrTooShort() {
        AppProperties empty = new AppProperties();
        assertThatThrownBy(() -> new JwtService(empty, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);

        AppProperties shortProps = new AppProperties();
        shortProps.getJwt().setSecretBase64(Base64.getEncoder().encodeToString("short".getBytes()));
        assertThatThrownBy(() -> new JwtService(shortProps, Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldIssueAndVerifyHs256TokenAndRejectExpiredOrWrongIssuer() {
        Clock fixed = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC);
        AppProperties props = new AppProperties();
        props.getJwt().setSecretBase64(VALID_SECRET);
        props.getJwt().setAccessTokenTtl(Duration.ofHours(8));

        JwtService service = new JwtService(props, fixed);
        JwtService.IssuedToken issued = service.issue(31L, UserRole.FT);

        var parsed = service.parseAndVerify(issued.accessToken());
        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(31L);
        assertThat(parsed.get().role()).isEqualTo(UserRole.FT);

        // Expired token
        Clock later = Clock.fixed(Instant.parse("2026-12-20T09:00:00Z"), ZoneOffset.UTC);
        JwtService laterService = new JwtService(props, later);
        assertThat(laterService.parseAndVerify(issued.accessToken())).isEmpty();

        // Wrong issuer
        AppProperties otherIssuer = new AppProperties();
        otherIssuer.getJwt().setSecretBase64(VALID_SECRET);
        otherIssuer.getJwt().setIssuer("other-issuer");
        assertThat(new JwtService(otherIssuer, fixed).parseAndVerify(issued.accessToken())).isEmpty();
    }
}
