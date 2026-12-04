package ru.habittracker.gateway;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import ru.habittracker.common.Api;

public final class GatewayService {
    private record SampleHabit(int id, String name, int streak) {}

    private static final List<SampleHabit> LESSON_SAMPLES = List.of(
            new SampleHabit(1, "Пить воду", 3),
            new SampleHabit(2, "Зарядка", 5),
            new SampleHabit(3, "Чтение 20 минут", 2)
    );
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private static final String PROFILES = System.getenv().getOrDefault("PROFILES_URL", "http://localhost:8081");
    private static final String HABITS = System.getenv().getOrDefault("HABITS_URL", "http://localhost:8082");
    private static final Map<String, String> ASSETS = Map.of(
            "/", "text/html; charset=utf-8",
            "/styles.css", "text/css; charset=utf-8",
            "/app.js", "text/javascript; charset=utf-8"
    );

    public static void main(String[] args) throws IOException {
        Api.start("gateway", 8080, GatewayService::handle);
    }

    private static int handle(HttpExchange exchange) throws IOException, InterruptedException {
        String path = exchange.getRequestURI().getPath();
        if (Api.route(exchange, "GET", "/health")) {
            return Api.health(exchange, "gateway");
        }
        if (Api.route(exchange, "GET", "/habits")) {
            return Api.json(exchange, 200, LESSON_SAMPLES);
        }
        if (path.equals("/api/profiles") || path.startsWith("/api/profiles/")) {
            return forward(exchange, PROFILES);
        }
        if (path.equals("/api/habits") || path.startsWith("/api/habits/")) {
            return forward(exchange, HABITS);
        }
        if (ASSETS.containsKey(path) && ("GET".equals(exchange.getRequestMethod()) || "HEAD".equals(exchange.getRequestMethod()))) {
            String resource = "/web" + (path.equals("/") ? "/index.html" : path);
            exchange.getResponseHeaders().set("Content-Security-Policy",
                    "default-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
            try (var stream = GatewayService.class.getResourceAsStream(resource)) {
                if (stream == null) {
                    return Api.error(exchange, 404, "Страница не найдена");
                }
                return Api.bytes(exchange, 200, ASSETS.get(path), stream.readAllBytes());
            }
        }
        if (Api.route(exchange, "GET", "/favicon.ico")) {
            return Api.bytes(exchange, 204, "image/x-icon", new byte[0]);
        }
        return Api.error(exchange, 404, "Маршрут не найден");
    }

    private static int forward(HttpExchange exchange, String backend) throws IOException, InterruptedException {
        var uri = exchange.getRequestURI();
        String query = uri.getRawQuery();
        URI destination = URI.create(backend + uri.getRawPath() + (query == null ? "" : "?" + query));
        byte[] body = Api.readBody(exchange);
        var request = HttpRequest.newBuilder(destination).timeout(Duration.ofSeconds(8))
                .method(exchange.getRequestMethod(), body.length == 0
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofByteArray(body));
        if (body.length > 0) {
            request.header("Content-Type", "application/json; charset=utf-8");
        }
        String profile = exchange.getRequestHeaders().getFirst("X-Profile-Id");
        if (profile != null) {
            request.header("X-Profile-Id", profile);
        }

        HttpResponse<byte[]> response;
        try {
            response = CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException failure) {
            return Api.error(exchange, 502, "Сервис сейчас недоступен");
        }
        return Api.bytes(exchange, response.statusCode(), "application/json; charset=utf-8", response.body());
    }
}
