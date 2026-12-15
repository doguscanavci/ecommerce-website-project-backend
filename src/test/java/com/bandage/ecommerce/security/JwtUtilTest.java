package com.bandage.ecommerce.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTest {

    private static final String SECRET = "test-only-not-a-secret-0123456789abcdef";
    private static final String OTHER_SECRET = "test-only-another-fake-secret-9876543210";

    /** Builds a JwtUtil the way Spring would: inject @Value fields, then run the @PostConstruct method. */
    private static JwtUtil jwtUtil(String secret, long expirationMs) {
        JwtUtil util = new JwtUtil();
        ReflectionTestUtils.setField(util, "secret", secret);
        ReflectionTestUtils.setField(util, "expirationMs", expirationMs);
        ReflectionTestUtils.invokeMethod(util, "initSigningKey");
        return util;
    }

    @Test
    void secretShorterThan32BytesIsRejectedAtStartup() {
        String thirtyOneBytes = "a".repeat(31);

        assertThatThrownBy(() -> jwtUtil(thirtyOneBytes, 60_000))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void missingSecretIsRejectedAtStartup() {
        assertThatThrownBy(() -> jwtUtil(null, 60_000))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void emailAndUserIdCanBeReadBackFromAGeneratedToken() {
        JwtUtil util = jwtUtil(SECRET, 60_000);

        String token = util.generateToken(42L, "user@example.com");

        assertThat(util.isTokenValid(token)).isTrue();
        assertThat(util.extractEmail(token)).isEqualTo("user@example.com");
        assertThat(util.extractUserId(token)).isEqualTo(42L);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        JwtUtil util = jwtUtil(SECRET, 60_000);
        String foreignToken = jwtUtil(OTHER_SECRET, 60_000).generateToken(42L, "user@example.com");

        assertThat(util.isTokenValid(foreignToken)).isFalse();
        assertThatThrownBy(() -> util.extractClaims(foreignToken)).isInstanceOf(JwtException.class);
    }

    @Test
    void unsignedTokenIsRejected() {
        JwtUtil util = jwtUtil(SECRET, 60_000);
        String unsigned = Jwts.builder()
                .subject("user@example.com")
                .claim("userId", 42L)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .compact();

        assertThat(util.isTokenValid(unsigned)).isFalse();
        assertThatThrownBy(() -> util.extractClaims(unsigned)).isInstanceOf(JwtException.class);
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtUtil util = jwtUtil(SECRET, 60_000);
        String token = util.generateToken(42L, "user@example.com");
        // Re-sign different claims with another key but keep the original header: the signature no longer matches.
        String forgedPayload = Jwts.builder()
                .subject("admin@example.com")
                .claim("userId", 1L)
                .signWith(Keys.hmacShaKeyFor(OTHER_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact()
                .split("\\.")[1];
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThat(util.isTokenValid(tampered)).isFalse();
    }

    @Test
    void malformedTokenIsRejected() {
        JwtUtil util = jwtUtil(SECRET, 60_000);

        assertThat(util.isTokenValid("not-a-jwt")).isFalse();
    }

    @Test
    void expiredTokenIsRejected() {
        JwtUtil util = jwtUtil(SECRET, -60_000);

        String token = util.generateToken(42L, "user@example.com");

        assertThat(util.isTokenValid(token)).isFalse();
    }
}
