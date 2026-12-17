package com.uth.smsguard;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Standalone loopback test against api.secure created on an ephemeral port. */
public final class DemoTransportFixture {
    public static void main(String[] args) throws Exception {
        DemoTransport client = new DemoTransport(Integer.parseInt(args[0]));
        check(client.post("login", "{\"account\":\"judge\",\"password\":\"wrong\"}", null).status == 403);
        check(client.health().status == 200);
        try {
            new DemoTransport("http://example.invalid");
            throw new AssertionError("Insecure build origin accepted");
        } catch (IllegalArgumentException expected) { /* Require TLS */ }
        String password = System.getenv("UTH_JUDGE_PASSWORD");
        DemoTransport.Response login = client.post("login",
                "{\"account\":\"judge\",\"password\":\"" + password + "\"}", null);
        check(login.status == 200);
        Matcher session = Pattern.compile("\"session\"\\s*:\\s*\"(Session [\\w-]+)\"").matcher(login.json);
        check(session.find());
        String key = session.group(1);
        try {
            DemoTransport.Response sms = client.post("sms", "{\"body\":\"Xin chào\"}", key);
            check(sms.status == 200 && sms.json.contains("\"risk\"") && sms.json.contains("\"action\""));
            check(client.post("resolve", "{\"role\":\"owner\"}", key).status == 403);
            check(client.post("sms", "{\"body\":\"hello\",\"retain\":true}", key).status == 403);
            for (int size : new int[]{1,2,3,16384,65537}) {
                byte[] raw = new byte[size];
                DemoTransport.Response file = client.upload("file", "{\"filename\":\".bin\"}", key,
                        new java.io.ByteArrayInputStream(raw), size);
                String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(raw));
                check(file.status == 200 && file.json.contains(digest));
            }
        } finally {
            check(client.post("logout", "{}", key).status == 204);
        }
        check(client.post("events", "{}", key).status == 403);
        System.out.println("Android HTTP: 15 checks passed");
    }

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
}
