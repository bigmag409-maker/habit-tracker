package ru.habittracker.common;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

public final class Api {
    private static final Gson JSON = new Gson();
    private static final int BODY_LIMIT = 8192;

    private Api() {}

    @FunctionalInterface
    public interface Handler {
        int handle(HttpExchange exchange) throws IOException, SQLException, InterruptedException;
    }

    public static void start(String name, int defaultPort, Handler handler) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", Integer.toString(defaultPort)));
        String host = System.getenv().getOrDefault("BIND_HOST", "0.0.0.0");
        var server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", exchange -> {
            int status = 500;
            try (exchange) {
                try {
                    status = handler.handle(exchange);
                } catch (RequestError invalid) {
                    status = error(exchange, invalid.status, invalid.getMessage());
                } catch (SQLException failure) {
                    System.err.println(name + " PostgreSQL: " + failure.getSQLState());
                    status = error(exchange, 503, "База данных недоступна");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    status = error(exchange, 503, "Запрос прерван");
                } catch (RuntimeException unexpected) {
                    System.err.println(name + " " + unexpected);
                    status = error(exchange, 500, "Ошибка сервера");
                }
            } finally {
                System.out.printf("%s %s %s %d%n", name, exchange.getRequestMethod(), exchange.getRequestURI().getPath(), status);
            }
        });
        server.start();
        System.out.printf("%s listening on %s:%d%n", name, host, port);
    }

    public static boolean route(HttpExchange exchange, String method, String path) {
        return exchange.getRequestMethod().equals(method) && exchange.getRequestURI().getPath().equals(path);
    }

    public static byte[] readBody(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(BODY_LIMIT + 1);
        if (bytes.length > BODY_LIMIT) {
            throw new RequestError(413, "Слишком большой запрос");
        }
        return bytes;
    }

    public static <T> T body(HttpExchange exchange, Class<T> type) throws IOException {
        try {
            T result = JSON.fromJson(new String(readBody(exchange), StandardCharsets.UTF_8), type);
            if (result != null) {
                return result;
            }
        } catch (JsonParseException ignored) {
            // The caller always receives the same error for malformed JSON.
        }
        throw new RequestError(400, "Некорректный JSON");
    }

    public static int json(HttpExchange exchange, int status, Object body) throws IOException {
        return bytes(exchange, status, "application/json; charset=utf-8", encode(body));
    }

    public static byte[] encode(Object value) {
        return JSON.toJson(value).getBytes(StandardCharsets.UTF_8);
    }

    public static int error(HttpExchange exchange, int status, String message) throws IOException {
        return json(exchange, status, Map.of("error", message));
    }

    public static int bytes(HttpExchange exchange, int status, String mime, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", mime);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        if (body.length == 0 || exchange.getRequestMethod().equals("HEAD")) {
            exchange.sendResponseHeaders(status, -1);
        } else {
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
        }
        return status;
    }

    public static int health(HttpExchange exchange, String service) throws IOException {
        return json(exchange, 200, Map.of("service", service, "status", "ok"));
    }

    public static String text(String input, int limit, String message) {
        if (input == null || input.isBlank() || input.strip().length() > limit || input.indexOf(0) >= 0) {
            throw new RequestError(400, message);
        }
        return input.strip();
    }

    public static UUID uuid(String input, String message) {
        if (input != null && input.length() == 36) {
            try {
                UUID parsed = UUID.fromString(input);
                if (parsed.toString().equalsIgnoreCase(input)) {
                    return parsed;
                }
            } catch (IllegalArgumentException ignored) {
                // Invalid input is reported as an API error.
            }
        }
        throw new RequestError(400, message);
    }

    public static final class RequestError extends RuntimeException {
        private final int status;

        public RequestError(int status, String message) {
            super(message);
            this.status = status;
        }
    }
}
