package com.paul.work_order_backend.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.paul.work_order_backend.config.AppProperties;
import com.paul.work_order_backend.entity.UserRole;
import java.text.ParseException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    public record IssuedToken(String accessToken, OffsetDateTime expiresAt) {
    }

    public record ParsedToken(Long userId, UserRole role, String jti) {
    }

    private final byte[] secretKeyBytes;
    private final AppProperties.Jwt jwtProps;
    private final Clock clock;

    public JwtService(AppProperties properties, Clock clock) {
        this.jwtProps = properties.getJwt();
        this.clock = clock;
        String encoded = jwtProps.getSecretBase64();
        if (encoded == null || encoded.isBlank()) {
            throw new IllegalStateException("JWT_SECRET_BASE64 is required and must not be blank.");
        }
        try {
            this.secretKeyBytes = Base64.getDecoder().decode(encoded.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("JWT_SECRET_BASE64 must be valid Base64.");
        }
        if (this.secretKeyBytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET_BASE64 must decode to at least 32 bytes for HS256.");
        }
    }

    public IssuedToken issue(Long userId, UserRole role) {
        Instant now = clock.instant();
        Instant exp = now.plus(jwtProps.getAccessTokenTtl());
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(userId))
                .claim("role", role.name())
                .issuer(jwtProps.getIssuer())
                .audience(jwtProps.getAudience())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(exp))
                .jwtID(UUID.randomUUID().toString())
                .build();
        try {
            SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            signedJWT.sign(new MACSigner(secretKeyBytes));
            return new IssuedToken(signedJWT.serialize(), OffsetDateTime.ofInstant(exp, ZoneOffset.UTC));
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign JWT token.", ex);
        }
    }

    public Optional<ParsedToken> parseAndVerify(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        try {
            SignedJWT jwt = SignedJWT.parse(rawToken);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())) {
                return Optional.empty();
            }
            if (!jwt.verify(new MACVerifier(secretKeyBytes))) {
                return Optional.empty();
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Instant now = clock.instant();
            Date exp = claims.getExpirationTime();
            if (exp == null || !exp.toInstant().isAfter(now)) {
                return Optional.empty();
            }
            if (!jwtProps.getIssuer().equals(claims.getIssuer())) {
                return Optional.empty();
            }
            List<String> audiences = claims.getAudience();
            if (audiences == null || !audiences.contains(jwtProps.getAudience())) {
                return Optional.empty();
            }
            String sub = claims.getSubject();
            String roleStr = claims.getStringClaim("role");
            String jti = claims.getJWTID();
            if (sub == null || roleStr == null || jti == null || jti.isBlank()) {
                return Optional.empty();
            }
            Long userId = Long.parseLong(sub);
            UserRole role = UserRole.valueOf(roleStr);
            return Optional.of(new ParsedToken(userId, role, jti));
        } catch (ParseException | JOSEException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
