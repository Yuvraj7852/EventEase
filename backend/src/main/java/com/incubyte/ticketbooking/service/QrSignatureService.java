package com.incubyte.ticketbooking.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

@Service
public class QrSignatureService {

    private static final String HMAC_ALG = "HmacSHA256";
    private final byte[] secretBytes;

    public QrSignatureService(
            @Value("${app.qr.secret:}") String qrSecret,
            @Value("${app.jwt.secret:default-fallback-dev-secret-change-in-prod}") String jwtSecret) {
        String effective = (qrSecret != null && !qrSecret.isBlank()) ? qrSecret.trim() : jwtSecret.trim();
        this.secretBytes = effective.getBytes(StandardCharsets.UTF_8);
    }

    public String sign(String ticketCode, Long eventId) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
            byte[] digest = mac.doFinal((ticketCode + ":" + eventId).getBytes(StandardCharsets.UTF_8));
            byte[] truncated = new byte[16];
            System.arraycopy(digest, 0, truncated, 0, 16);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(truncated);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign QR ticket", ex);
        }
    }

    public boolean verify(String ticketCode, Long eventId, String signature) {
        if (signature == null || signature.isBlank()) {
            return false;
        }
        String expected = sign(ticketCode, eventId);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().getBytes(StandardCharsets.UTF_8));
    }
}
