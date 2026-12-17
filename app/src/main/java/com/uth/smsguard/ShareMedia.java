package com.uth.smsguard;

final class ShareMedia {
    static final int MAX_BYTES = 4_400_000;

    private static String format(String mime) {
        if ("image/jpeg".equals(mime)) return "jpeg";
        if ("image/png".equals(mime)) return "png";
        if ("audio/wav".equals(mime) || "audio/x-wav".equals(mime)) return "wav";
        if ("audio/flac".equals(mime) || "audio/x-flac".equals(mime)) return "flac";
        return "";
    }

    static boolean allowed(String scheme, String mime, boolean granted) {
        return granted && "content".equals(scheme) && !format(mime).isEmpty();
    }

    static boolean matches(String declared, String actual, byte[] bytes) {
        if (bytes == null || bytes.length > MAX_BYTES || !format(declared).equals(format(actual))) return false;
        switch (format(actual)) {
            case "jpeg": return prefix(bytes, 0, 255,216,255);
            case "png": return prefix(bytes, 0, 137,80,78,71,13,10,26,10);
            case "wav": return prefix(bytes, 0, 'R','I','F','F') && prefix(bytes, 8, 'W','A','V','E');
            case "flac": return prefix(bytes, 0, 'f','L','a','C');
            default: return false;
        }
    }

    private static boolean prefix(byte[] bytes, int offset, int... values) {
        if (bytes.length < offset + values.length) return false;
        for (int i = 0; i < values.length; i++) {
            if ((bytes[offset+i] & 255) != values[i]) return false;
        }
        return true;
    }
}
