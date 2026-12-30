package com.smart.common.api;

import com.smart.common.exception.BusinessException;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;

public record SortCursor(String context, String sortValue, Long id) {

    public static String context(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(String.join("", parts).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public String encode() {
        String value = context + "|" + sortValue + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    public static SortCursor decode(String encoded, String expectedContext) {
        if (encoded == null || encoded.isBlank()) {
            return null;
        }
        try {
            if (encoded.length() > 512) {
                throw invalid();
            }
            String decoded = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
            String[] parts = decoded.split("\\|", -1);
            if (parts.length != 3) {
                throw invalid();
            }
            SortCursor cursor = new SortCursor(parts[0], parts[1], Long.valueOf(parts[2]));
            if (!cursor.context.equals(expectedContext) || cursor.sortValue.isBlank() || cursor.id <= 0) {
                throw invalid();
            }
            return cursor;
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException exception) {
            throw invalid();
        }
    }

    public static BusinessException invalid() {
        return new BusinessException("CURSOR_INVALID", "分页游标无效或已不适用于当前查询", HttpStatus.BAD_REQUEST);
    }
}
