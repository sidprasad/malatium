package org.alloytools.counterfactual;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Exercise the real HTTP handler and bundled resources, without opening ports. */
final class BridgeTest extends HttpExchange {
    private final Headers headers = new Headers();
    private final Headers response = new Headers();
    private final URI uri;
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
    private final String input;
    private int code;

    private BridgeTest(String path, String message) {
        uri = URI.create(path);
        headers.set("Host", "127.0.0.1:8300");
        input = message;
        if (message != null) {
            headers.set("Content-Type", "application/json");
            headers.set("Origin", "http://127.0.0.1:8300");
        }
    }
    public Headers getRequestHeaders() { return headers; }
    public Headers getResponseHeaders() { return response; }
    public URI getRequestURI() { return uri; }
    public String getRequestMethod() { return input == null ? "GET" : "POST"; }
    public HttpContext getHttpContext() { return null; }
    public void close() {}
    public InputStream getRequestBody() { return new ByteArrayInputStream(input.getBytes(UTF_8)); }
    public OutputStream getResponseBody() { return body; }
    public void sendResponseHeaders(int status, long n) { code=status; }
    public InetSocketAddress getRemoteAddress() { return getLocalAddress(); }
    public int getResponseCode() { return code; }
    public InetSocketAddress getLocalAddress() { return new InetSocketAddress("127.0.0.1",8300); }
    public String getProtocol() { return "HTTP/1.1"; }
    public Object getAttribute(String key) { return null; }
    public void setAttribute(String key,Object value) {}
    public void setStreams(InputStream in,OutputStream out) {}
    public HttpPrincipal getPrincipal() { return null; }

    private String get(int expected) throws Exception {
        Bridge.handle(this);
        assert code == expected : uri + ": " + code;
        return body.toString(UTF_8);
    }
    static String post(String path, String request) throws Exception {
        return new BridgeTest(path + "message", request).get(200);
    }

    public static void main(String[] args) throws Exception {
        String link = Bridge.register(Explore.run("examples/storage.als",0));
        String path = "/" + Bridge.attach(link) + "/";
        assert new BridgeTest(path,null).get(200).contains("main.bundle.js");
        var js = new BridgeTest(path+"main.bundle.js",null);
        assert js.get(200).contains("Find a counterfactual");
        assert js.response.getFirst("Content-Type").contains("javascript");
        assert new BridgeTest(path+"message","{\"type\":\"data\"}").get(200).contains("nearMissOptions");
        String click = """
            {"type":"click","payload":{"onClick":"near-miss","context":{"keep":[],"previous":[]}}}
            """;
        String witness = new BridgeTest(path+"message",click).get(200);
        assert witness.contains("Disk$") && witness.contains("separated");
        String pinned = post(path, click.replace("\"keep\":[]", "\"keep\":[0,1]"));
        assert pinned.contains("fixed-unsat") && pinned.contains("\"keep\":[0,1]") : pinned;
        new BridgeTest(path+"../src/NearMiss.java",null).get(404);
        new BridgeTest("/not-a-session/",null).get(403);
        var wrongOrigin = new BridgeTest(path+"message",click);
        wrongOrigin.headers.set("Origin","http://other.invalid");
        wrongOrigin.get(403);
        System.out.println("PASS  packaged assets and HTTP handler, message routing, session isolation");
    }
}
