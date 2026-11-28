package uk.ac.ed.acp.cw2.testing;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class ReferenceHttpServer implements AutoCloseable {
    private final HttpServer server;
    private final Queue<String> requests = new ConcurrentLinkedQueue<>();

    public static ReferenceHttpServer start() {
        try {
            return new ReferenceHttpServer();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private ReferenceHttpServer() throws IOException {
        List<String> paths = List.of("drones.json", "drones-for-service-points.json", "service-points.json",
                "restricted-areas.json");
        var responses = new java.util.HashMap<String, byte[]>();
        for (String path : paths) {
            responses.put("/" + path, ReferenceFixtures.bytes(path));
        }
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                String path = exchange.getRequestURI().getPath();
                requests.add(exchange.getRequestMethod() + " " + path);
                byte[] response = responses.get(path);
                if (response == null) {
                    exchange.sendResponseHeaders(404, -1);
                } else {
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, response.length);
                    exchange.getResponseBody().write(response);
                }
            }
        });
        server.start();
    }

    public String endpoint() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/";
    }

    public List<String> requests() {
        return List.copyOf(requests);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
