package com.openscriptmanager.security;

import com.openscriptmanager.config.ApiSettings;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

public final class ApiTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private ApiTokenService() {
    }

    public record GeneratedToken(String token, String salt, String hash) {
    }

    public static GeneratedToken generate() {
        byte[] tokenBytes = new byte[32];
        byte[] salt = new byte[16];
        RANDOM.nextBytes(tokenBytes);
        RANDOM.nextBytes(salt);
        String token = ENCODER.encodeToString(tokenBytes);
        return new GeneratedToken(token, ENCODER.encodeToString(salt), hash(token, salt));
    }

    public static boolean verify(String token, ApiSettings settings) {
        if (token == null || token.isBlank() || settings == null || !settings.hasToken()) {
            return false;
        }
        try {
            byte[] salt = DECODER.decode(settings.tokenSalt());
            return MessageDigest.isEqual(
                    DECODER.decode(settings.tokenHash()),
                    DECODER.decode(hash(token, salt)));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String hash(String token, byte[] salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            return ENCODER.encodeToString(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
