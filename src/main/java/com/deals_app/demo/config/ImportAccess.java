package com.deals_app.demo.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Only for the legacy server-to-server bulk import endpoints. */
public final class ImportAccess {
    private ImportAccess() {}

    public static void check(String token) {
        String expected = System.getenv("MERCHANT_IMPORT_TOKEN");
        if (expected == null || expected.isBlank() || token == null ||
            !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                                   token.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bulk import is restricted.");
        }
    }
}
