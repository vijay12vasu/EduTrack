package com.edutrack.activityservice.security;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

class JwtServiceSecurityTests {

    @Test
    void acceptsTheUserServiceHs256ClaimsAndRejectsATamperedSignature() {
        String testSecret = testSecret();
        JwtService verifier = new JwtService(new JwtProperties(testSecret));
        SecretKey key = Keys.hmacShaKeyFor(testSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Instant now = Instant.now();
        String issuedToken = Jwts.builder()
                .subject("student-123")
                .claim("email", "student@example.test")
                .claim("fullName", "Test Student")
                .claim("role", "STUDENT")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(60)))
                .signWith(key)
                .compact();

        var claims = verifier.parseAndValidate(issuedToken);
        assertEquals("student-123", claims.getSubject());
        assertEquals("STUDENT", claims.get("role", String.class));

        String[] parts = issuedToken.split("\\.");
        char replacement = parts[2].charAt(0) == 'A' ? 'B' : 'A';
        parts[2] = replacement + parts[2].substring(1);
        assertThrows(JwtException.class, () -> verifier.parseAndValidate(String.join(".", parts)));
    }

    @Test
    void jwtSecretMustBePresentAndAtLeastThirtyTwoCharacters() {
        var validator = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(validator.validate(new JwtProperties(null)).isEmpty());
        assertFalse(validator.validate(new JwtProperties("short")).isEmpty());
        assertTrue(validator.validate(new JwtProperties(testSecret())).isEmpty());
    }

    private String testSecret() {
        return java.util.UUID.randomUUID().toString() + java.util.UUID.randomUUID().toString();
    }
}
