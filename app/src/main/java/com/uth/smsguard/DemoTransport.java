package com.uth.smsguard;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Debug USB tunnel only; neither incoming URIs nor redirects can select a host. */
final class DemoTransport {
    private final int port;
    DemoTransport(int port) { this.port = port; }

    static final class Response {
        final int status;
        final String json;
        Response(int status, String json) { this.status = status; this.json = json; }
    }

    Response post(String route, String json, String session) throws IOException {
        if (!route.matches("[a-z]+")) throw new IllegalArgumentException("Invalid API route");
        URL url = new URL("http", "127.0.0.1", port, "/api/v2/" + route);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
        try {
            connection.setRequestMethod("POST");
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(4000);
            connection.setReadTimeout(45000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            if (session != null) connection.setRequestProperty("Authorization", session);
            byte[] payload = json.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream stream = connection.getOutputStream()) { stream.write(payload); }
            int status = connection.getResponseCode();
            if (status != 200) return new Response(status, "");
            try (InputStream stream = connection.getInputStream()) {
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    if (data.size() + count > 262144) throw new IOException("Response exceeds limit");
                    data.write(buffer, 0, count);
                }
                return new Response(status, data.toString("UTF-8"));
            }
        } finally {
            connection.disconnect();
        }
    }
}
