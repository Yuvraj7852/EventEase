package com.incubyte.ticketbooking.security;

import com.incubyte.ticketbooking.entity.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-key-with-at-least-32-chars";

    private final JwtService jwtService = new JwtService(SECRET, 60);

    @Test
    void tokenCarriesEmailAndRole() {
        String token = jwtService.generateToken("asha@example.com", Role.ADMIN);

        Claims claims = jwtService.parseToken(token);

        assertEquals("asha@example.com", jwtService.extractEmail(claims));
        assertEquals("ADMIN", jwtService.extractRole(claims));
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = jwtService.generateToken("asha@example.com", Role.USER);
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertThrows(JwtException.class, () -> jwtService.parseToken(tampered));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        JwtService otherService = new JwtService("a-completely-different-secret-key-32-chars!", 60);
        String token = otherService.generateToken("asha@example.com", Role.ADMIN);

        assertThrows(JwtException.class, () -> jwtService.parseToken(token));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService expiredService = new JwtService(SECRET, -1);
        String token = expiredService.generateToken("asha@example.com", Role.USER);

        assertThrows(JwtException.class, () -> jwtService.parseToken(token));
    }

    @Test
    void shortSecretIsRejectedAtStartup() {
        assertThrows(IllegalArgumentException.class, () -> new JwtService("too-short", 60));
    }
}
