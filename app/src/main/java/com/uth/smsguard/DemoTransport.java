package com.uth.smsguard;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Build-selected origin. Only the explicit debugging constructor uses loopback. */
final class DemoTransport {
    private final String origin;
    DemoTransport(int port) { origin = "http://127.0.0.1:"+port; }
    DemoTransport(String origin) {
        if (!origin.matches("https://[A-Za-z0-9.-]+(:[0-9]{1,5})?"))
            throw new IllegalArgumentException("HTTPS required");
        this.origin=origin;
    }

    static final class Response {
        final int status;
        final String json;
        Response(int status, String json) { this.status = status; this.json = json; }
    }
    private interface Writer { void write(OutputStream out) throws IOException; }

    Response post(String route, String json, String session) throws IOException {
        byte[] payload=json.getBytes(StandardCharsets.UTF_8);
        return send(route,session,payload.length,out -> out.write(payload));
    }

    Response health() throws IOException { return send("health",null,0,null); }
    Response capabilities() throws IOException { return send("capabilities",null,0,null); }

    Response upload(String route,String fields,String session,InputStream raw,int size) throws IOException {
        if (!route.matches("file|video|audio|image") || size<=0 || size>24*1024*1024 ||
            !fields.startsWith("{") || !fields.endsWith("}")) throw new IOException("Invalid upload");
        byte[] head=(fields.substring(0,fields.length()-1)+(fields.length()>2?",":"")+"\"base64\":\"").getBytes(StandardCharsets.UTF_8);
        int length=head.length+4*((size+2)/3)+2;
        return send(route,session,length,out -> {
            out.write(head);
            OutputStream sink=new FilterOutputStream(out){
                @Override public void close() throws IOException { flush(); }
                @Override public void write(byte[] b,int off,int len) throws IOException { out.write(b,off,len); }
            };
            try (OutputStream encoded=Base64.getEncoder().wrap(sink)) {
                byte[] buf=new byte[16384];
                int left=size;
                while (left>0) {
                    int n=raw.read(buf,0,Math.min(buf.length,left));
                    if(n<=0) throw new EOFException();
                    encoded.write(buf,0,n);
                    left-=n;
                }
                if(raw.read()!=-1) throw new IOException("Size changed");
            }
            out.write('"'); out.write('}');
        });
    }

    private Response send(String route,String session,int size,Writer writer) throws IOException {
        if (!MobilePolicy.validRoute(route)) throw new IllegalArgumentException("Invalid API route");
        URL url=new URL(origin+"/api/v2/"+route);
        HttpURLConnection c=(HttpURLConnection)url.openConnection(Proxy.NO_PROXY);
        try {
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(6000);
            c.setReadTimeout(60000);
            if(session!=null) c.setRequestProperty("Authorization",session);
            if(writer!=null){
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type","application/json");
                c.setFixedLengthStreamingMode(size);
                try(OutputStream out=new BufferedOutputStream(c.getOutputStream())) { writer.write(out); }
            }
            int status=c.getResponseCode();
            if(status!=200) return new Response(status,"");
            try(InputStream stream=c.getInputStream()){
                ByteArrayOutputStream data=new ByteArrayOutputStream();
                byte[] buffer=new byte[8192];
                int count;
                while((count=stream.read(buffer))!=-1){
                    if(data.size()+count>524288) throw new IOException("Response exceeds limit");
                    data.write(buffer,0,count);
                }
                return new Response(status,data.toString("UTF-8"));
            }
        } finally { c.disconnect(); }
    }
}
