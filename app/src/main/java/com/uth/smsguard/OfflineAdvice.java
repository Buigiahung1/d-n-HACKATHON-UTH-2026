package com.uth.smsguard;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local hints only: no network, no identity claim and no raw text in output. */
final class OfflineAdvice {
    private static final Pattern AUTHORITY = Pattern.compile("(?i)https?://([^/?#\\s]+)");
    private static final Pattern ADDRESS = Pattern.compile("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?::[0-9]+)?|\\[[0-9a-f:]+\\](?::[0-9]+)?");
    private static final Pattern PAYMENT = Pattern.compile("\\b(ck|chuyen tien|chuyen khoan|chuyen gap)\\b");
    private static final Pattern CHANGE = Pattern.compile("\\b(doi so|so moi|tai khoan moi|hu mic|dung goi|giu bi mat)\\b");

    static String review(String text) {
        if (text.length() > 16000) return "Văn bản quá dài để kiểm tra nhanh.";
        String folded = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ','d').replaceAll("\\s+", " ");
        StringBuilder advice = new StringBuilder();
        if (PAYMENT.matcher(folded).find() && CHANGE.matcher(folded).find())
            advice.append("Dừng chuyển tiền. Hãy gọi số cũ đã lưu và xác minh với người thân. ");
        Matcher urls = AUTHORITY.matcher(folded);
        boolean userInfo = false, encoded = false, ip = false;
        while (urls.find()) {
            String authority = urls.group(1);
            userInfo |= authority.contains("@");
            String host = authority.substring(authority.lastIndexOf('@') + 1);
            encoded |= host.startsWith("xn--") || host.contains(".xn--");
            ip |= ADDRESS.matcher(host).matches();
        }
        if (userInfo) advice.append("Có @ trước địa chỉ đích. ");
        if (encoded) advice.append("Tên miền Punycode có thể gây nhầm lẫn. ");
        if (ip) advice.append("Liên kết dùng địa chỉ IP. ");
        return advice.toString().trim();
    }
}
