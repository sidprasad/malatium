package org.alloytools.counterfactual;

import java.awt.Desktop;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.swing.*;
import com.sun.net.httpserver.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** One loopback server per Analyzer, a separate capability URL per solved command. */
public final class Bridge {
    private static final Map<String,Result> results = new LinkedHashMap<>();
    private static HttpServer server;
    private static final Map<String,Provider> open = new LinkedHashMap<>();

    public static synchronized String register(Result result) {
        String key = UUID.randomUUID().toString();
        results.put(key, result);
        if (results.size() > 32) {
            String oldest = results.keySet().iterator().next();
            results.remove(oldest);
            open.remove(oldest);
        }
        return "CND: " + key;
    }

    public static void browse(String link) {
        CompletableFuture.runAsync(() -> {
            try {
                URI uri = start(link);
                System.out.println("Cope and Drag: " + uri);
                try {
                    Desktop.getDesktop().browse(uri);
                } catch (Exception e) {
                    SwingUtilities.invokeLater(() -> JOptionPane.showInputDialog(null,
                        "Open this address in your browser", uri.toString()));
                }
            } catch (Exception e) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null, e.toString(),
                    "Could not open Cope and Drag", JOptionPane.ERROR_MESSAGE));
            }
        });
    }

    static synchronized String attach(String link) throws IOException {
        String key = link.substring("CND: ".length());
        Result r = results.get(key);
        if (r == null) throw new IOException("Result expired. Execute the Alloy command again.");
        open.computeIfAbsent(key, ignored -> new Provider(r));
        return key;
    }

    static synchronized URI start(String link) throws IOException {
        String key = attach(link);
        if (server == null) {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/", Bridge::handle);
            s.setExecutor(Executors.newFixedThreadPool(4, task -> {
                Thread t = new Thread(task, "Cope and Drag");
                t.setDaemon(true);
                return t;
            }));
            s.start();
            server = s;
        }
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/" + key + "/");
    }

    private static void respond(HttpExchange ex, int status, String type, byte[] content) throws IOException {
        var h = ex.getResponseHeaders();
        h.set("Content-Type", type);
        h.set("Cache-Control", "no-store");
        h.set("Referrer-Policy", "no-referrer");
        h.set("X-Content-Type-Options", "nosniff");
        h.set("X-Frame-Options", "DENY");
        ex.sendResponseHeaders(status, content.length);
        ex.getResponseBody().write(content);
    }

    static String type(String path) {
        if (path.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (path.endsWith(".css")) return "text/css; charset=utf-8";
        if (path.endsWith(".html")) return "text/html; charset=utf-8";
        if (path.endsWith(".woff2")) return "font/woff2";
        if (path.endsWith(".woff")) return "font/woff";
        if (path.endsWith(".ttf")) return "font/ttf";
        if (path.endsWith(".png")) return "image/png";
        if (path.endsWith(".svg")) return "image/svg+xml";
        if (path.endsWith(".json")) return "application/json";
        return "application/octet-stream";
    }

    static void handle(HttpExchange ex) throws IOException {
        try (ex) {
            String authority = "127.0.0.1:" + ex.getLocalAddress().getPort();
            var headers = ex.getRequestHeaders();
            String origin = headers.getFirst("Origin");
            String[] parts = ex.getRequestURI().getRawPath().split("/", 3);
            Provider session;
            synchronized (Bridge.class) {
                session = parts.length == 3 ? open.get(parts[1]) : null;
            }
            if (session == null || !authority.equals(headers.getFirst("Host"))
                || (origin != null && !origin.equals("http://" + authority))) {
                respond(ex, 403, "text/plain", "Unknown Alloy session".getBytes(UTF_8));
                return;
            }
            String path = parts[2].isEmpty() ? "index.html" : parts[2];
            if ("POST".equals(ex.getRequestMethod()) && path.equals("message")
                && "application/json".equals(headers.getFirst("Content-Type"))) {
                try {
                    byte[] bytes = ex.getRequestBody().readNBytes(1_048_577);
                    if (bytes.length > 1_048_576) throw new IllegalArgumentException("Request too large");
                    String reply = session.respond(new String(bytes, UTF_8));
                    respond(ex, 200, "application/json", reply.getBytes(UTF_8));
                } catch (RuntimeException error) {
                    respond(ex, 400, "text/plain; charset=utf-8", error.toString().getBytes(UTF_8));
                }
                return;
            }
            if ("GET".equals(ex.getRequestMethod()) && path.matches("[A-Za-z0-9_./-]+") && !path.contains("..")) {
                try (InputStream in = Bridge.class.getResourceAsStream("/web/" + path)) {
                    if (in != null) {
                        respond(ex, 200, type(path), in.readAllBytes());
                        return;
                    }
                }
            }
            respond(ex, 404, "text/plain", "Not found".getBytes(UTF_8));
        }
    }
}
