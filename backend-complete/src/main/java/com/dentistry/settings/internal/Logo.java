package com.dentistry.settings.internal;

import com.dentistry.shared.web.ApiException;

/** The clinic's logo. The type is read from the picture itself, not from what the browser says it is. */
record Logo(byte[] bytes, String type) {

    static Logo of(byte[] bytes) {
        return new Logo(bytes, typeOf(bytes));
    }

    private static String typeOf(byte[] b) {
        if (startsWith(b, 0, 0x89, 'P', 'N', 'G')) return "image/png";
        if (startsWith(b, 0, 0xFF, 0xD8, 0xFF)) return "image/jpeg";
        if (startsWith(b, 0, 'R', 'I', 'F', 'F') && startsWith(b, 8, 'W', 'E', 'B', 'P')) return "image/webp";
        throw ApiException.invalid("The logo must be a PNG, JPEG or WebP picture");
    }

    private static boolean startsWith(byte[] bytes, int at, int... expected) {
        if (bytes.length < at + expected.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if ((bytes[at + i] & 0xFF) != expected[i]) return false;
        }
        return true;
    }
}
