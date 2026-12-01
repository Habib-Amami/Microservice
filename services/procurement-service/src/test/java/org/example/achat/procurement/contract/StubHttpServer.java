package org.example.achat.procurement.contract;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Minimal HTTP stub for consumer-side contract tests. It records the exact
 * method, path, query, headers and body Feign sent, and returns a canned JSON
 * response so the test exercises real Feign encoding and decoding.
 */
public final class StubHttpServer implements AutoCloseable {

    public record Request(
            String method,
            String path,
            String query,
            Map<String, String> headers,
            String body) {

        public String header(String name) {
            return headers.get(name);
        }
    }

    private record Response(int status, String body) {
    }

    private final HttpServer server;
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private final Map<String, Response> responses = new ConcurrentHashMap<>();

    private StubHttpServer(HttpServer server) {
        this.server = server;
    }

    public static StubHttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            StubHttpServer stub = new StubHttpServer(server);
            server.createContext("/", stub::handle);
            server.start();
            return stub;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not start contract stub", exception);
        }
    }

    public StubHttpServer respond(String method, String path, int status, String json) {
        responses.put(method + " " + path, new Response(status, json));
        return this;
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public List<Request> requests() {
        return List.copyOf(requests);
    }

    public Request onlyRequest() {
        if (requests.size() != 1) {
            throw new AssertionError("Expected exactly one request but got " + requests);
        }
        return requests.get(0);
    }

    public void clearRequests() {
        requests.clear();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        exchange.getRequestHeaders().forEach(
                (name, values) -> headers.put(name, String.join(",", values)));
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        requests.add(new Request(method, path, exchange.getRequestURI().getRawQuery(), headers, body));

        Response response = responses.getOrDefault(
                method + " " + path,
                new Response(500, "{\"error\":\"unexpected request " + method + " " + path + "\"}"));
        byte[] payload = response.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(response.status(), payload.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(payload);
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
