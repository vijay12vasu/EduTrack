package com.edutrack.userservice.security;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.edutrack.userservice.domain.Role;
import com.edutrack.userservice.domain.User;

import io.jsonwebtoken.JwtException;

class JwtServiceSecurityTests {

    @Test
    void generatedTokenRetainsClaimsAndRejectsTampering() {
        JwtService jwtService = new JwtService(new JwtProperties(testSecret(), 60_000));
        User user = User.builder()
                .id("student-123")
                .email("student@example.test")
                .fullName("Test Student")
                .role(Role.STUDENT)
                .build();

        String token = jwtService.generateAccessToken(user);
        var claims = jwtService.parseAndValidate(token);
        assertEquals("student-123", claims.getSubject());
        assertEquals("student@example.test", claims.get("email", String.class));
        assertEquals("STUDENT", claims.get("role", String.class));
        assertEquals("Test Student", claims.get("fullName", String.class));

        String[] parts = token.split("\\.");
        char replacement = parts[2].charAt(0) == 'A' ? 'B' : 'A';
        parts[2] = replacement + parts[2].substring(1);
        assertThrows(JwtException.class, () -> jwtService.parseAndValidate(String.join(".", parts)));
    }

    @Test
    void jwtSecretMustBePresentAndAtLeastThirtyTwoCharacters() {
        var validator = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();
        assertFalse(validator.validate(new JwtProperties(null, 60_000)).isEmpty());
        assertFalse(validator.validate(new JwtProperties("short", 60_000)).isEmpty());
        assertTrue(validator.validate(new JwtProperties(testSecret(), 60_000)).isEmpty());
    }

    private String testSecret() {
        return java.util.UUID.randomUUID().toString() + java.util.UUID.randomUUID().toString();
    }
}
