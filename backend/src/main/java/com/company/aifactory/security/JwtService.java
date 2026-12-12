package com.company.aifactory.security;

import com.company.aifactory.config.AppProperties;
import com.company.aifactory.user.User;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/** Issues and verifies HS256 JWTs. Access and refresh tokens are told apart by the "typ" claim. */
@Service
public class JwtService {

    public static final String TYPE_CLAIM = "typ";
    public static final String ACCESS = "access";
    public static final String REFRESH = "refresh";

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;
    private final AppProperties.Security props;

    public JwtService(AppProperties properties) {
        this.props = properties.security();
        SecretKey key = secretKey(props.jwtSecret());
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    public static SecretKey secretKey(String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 bytes long");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    public String accessToken(User user) {
        return issue(user, ACCESS, Duration.ofMinutes(props.accessTokenMinutes()));
    }

    public String refreshToken(User user) {
        return issue(user, REFRESH, Duration.ofDays(props.refreshTokenDays()));
    }

    public long accessTtlSeconds() {
        return props.accessTokenMinutes() * 60L;
    }

    /** Validates a refresh token and returns the user id it belongs to. */
    public UUID parseRefreshToken(String token) {
        Jwt jwt = decoder.decode(token);
        if (!REFRESH.equals(jwt.getClaimAsString(TYPE_CLAIM))) {
            throw new JwtException("Not a refresh token");
        }
        return UUID.fromString(jwt.getSubject());
    }

    private String issue(User user, String type, Duration ttl) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ai-software-factory")
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .id(UUID.randomUUID().toString())
                .claim("role", user.getRole().name())
                .claim(TYPE_CLAIM, type)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
