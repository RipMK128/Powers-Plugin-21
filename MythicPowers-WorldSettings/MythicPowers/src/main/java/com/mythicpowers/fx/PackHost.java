package com.mythicpowers.fx;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * A tiny web server on a port of its own (sounds.port) that hands out MythicPowers' resource pack and nothing else, for
 * servers where it can't go through the game's own port (see GamePort).
 */
final class PackHost implements AutoCloseable {

    private final HttpServer server;
    private final ExecutorService threads;

    PackHost(int port, Supplier<byte[]> pack) throws IOException {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        threads = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "MythicPowers resource pack");
            t.setDaemon(true);
            return t;
        });
        server.createContext("/", exchange -> answer(exchange, pack.get()));
        server.setExecutor(threads);
        server.start();
    }

    /** True for the pack's own address on this server, like /MythicPowers-Resource-Pack-1a2b3c4d.zip. */
    static boolean isPack(String path) {
        return path != null && path.startsWith("/MythicPowers-Resource-Pack") && path.endsWith(".zip");
    }

    private static void answer(HttpExchange exchange, byte[] body) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();
            boolean head = "HEAD".equalsIgnoreCase(method);
            if (!head && !"GET".equalsIgnoreCase(method)) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            if (body == null || !isPack(path)) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "application/zip");
            if (head) {
                exchange.sendResponseHeaders(200, -1);
                return;
            }
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        } finally {
            exchange.close();
        }
    }

    @Override
    public void close() {
        server.stop(0);
        threads.shutdownNow();
    }
}
