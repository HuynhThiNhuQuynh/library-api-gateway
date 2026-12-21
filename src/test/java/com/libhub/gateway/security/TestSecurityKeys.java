/*
 * Fixture test: sinh RSA/key ngẫu nhiên trong JVM test, không sử dụng .env
 * hoặc bất kỳ khóa thật nào của LibHub. Chỉ public key được ghi vào temp.
 */
package com.libhub.gateway.security;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.test.context.DynamicPropertyRegistry;

public final class TestSecurityKeys {
    static final KeyPair RSA = generateKeyPair();
    static final Path PEM = writePublicKey();
    static final String INTERNAL_KEY = generateInternalKey();

    private TestSecurityKeys() {}

    public static void register(DynamicPropertyRegistry registry) {
        registry.add("libhub.security.public-key-location", () -> PEM.toUri().toString());
        registry.add("libhub.security.introspection-key", () -> INTERNAL_KEY);
        registry.add("libhub.security.introspection-timeout", () -> "2s");
    }

    static KeyPair generateKeyPair() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException("Cannot generate test RSA key", e);
        }
    }

    private static Path writePublicKey() {
        try {
            Path path = Files.createTempFile("libhub-gateway-test-public-", ".pem");
            String pem = "-----BEGIN PUBLIC KEY-----\n"
                    + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(RSA.getPublic().getEncoded())
                    + "\n-----END PUBLIC KEY-----\n";
            Files.writeString(path, pem, StandardCharsets.US_ASCII);
            path.toFile().deleteOnExit();
            return path;
        } catch (Exception e) {
            throw new IllegalStateException("Cannot write test public key", e);
        }
    }

    private static String generateInternalKey() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
