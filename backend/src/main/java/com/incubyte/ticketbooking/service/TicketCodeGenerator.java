package com.incubyte.ticketbooking.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

// Generates unguessable QR ticket codes (TK- + 22 URL-safe Base64 chars from 16 random bytes).
@Component
public class TicketCodeGenerator {

    private static final int TOKEN_BYTES = 16;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    public String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return "TK-" + ENCODER.encodeToString(bytes);
    }
}
