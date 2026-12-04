package ru.habittracker.habits;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import ru.habittracker.common.Api;
import ru.habittracker.common.Database;

public final class HabitsService {
    private static final Set<String> COLORS = Set.of("green", "purple", "orange", "blue");
    private static final Pattern CHECK_IN = Pattern.compile("/api/habits/([^/]+)/check-ins/([^/]+)");
    private static final ZoneId TIME_ZONE = ZoneId.of(System.getenv().getOrDefault("APP_TIME_ZONE", "Europe/Moscow"));
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    private final HabitsRepository repository;
    private final String profiles;
    private final ActivityClient activity;

    record NewHabit(String title, String color) {}

    HabitsService(HabitsRepository repository, String profiles, ActivityClient activity) {
        this.repository = repository;
        this.profiles = profiles;
        this.activity = activity;
    }

    public static void main(String[] args) throws IOException, SQLException {
        var database = new Database();
        var repository = new HabitsRepository(database);
        repository.initialize();
        var activity = new ActivityClient(HTTP, System.getenv().getOrDefault("ACTIVITY_URL", "http://localhost:8083"));
        var service = new HabitsService(repository, System.getenv().getOrDefault("PROFILES_URL", "http://localhost:8081"), activity);
        Api.start("habits", 8082, exchange -> {
            if (Api.route(exchange, "GET", "/health")) {
                try (var db = database.connect()) {
                    return Api.health(exchange, "habits");
                }
            }
            return service.handle(exchange);
        });
    }

    private int handle(HttpExchange exchange) throws IOException, SQLException, InterruptedException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        var checkIn = CHECK_IN.matcher(path);
        if (Api.route(exchange, "GET", "/api/habits")) {
            return Api.json(exchange, 200, repository.forWeek(profile(exchange), week(exchange)));
        }
        if (Api.route(exchange, "POST", "/api/habits")) {
            var id = profile(exchange);
            var input = Api.body(exchange, NewHabit.class);
            String title = Api.text(input.title(), 80, "Название должно содержать от 1 до 80 символов");
            String color = input.color() == null ? "green" : input.color();
            if (!COLORS.contains(color)) {
                return Api.error(exchange, 400, "Неизвестный цвет привычки");
            }
            verifyProfile(id);
            var habit = repository.create(id, title, color);
            activity.send("created", habit.id(), null);
            return Api.json(exchange, 201, habit);
        }
        if (checkIn.matches() && (method.equals("PUT") || method.equals("DELETE"))) {
            var profile = profile(exchange);
            var habit = Api.uuid(checkIn.group(1), "Неверный ID привычки");
            var date = date(checkIn.group(2));
            if (date.isAfter(LocalDate.now(TIME_ZONE))) {
                return Api.error(exchange, 400, "Нельзя поставить отметку на будущую дату");
            }
            if (!repository.exists(profile, habit)) {
                return Api.error(exchange, 404, "Привычка не найдена");
            }
            boolean completed = method.equals("PUT");
            if (repository.setCompleted(habit, date, completed)) {
                activity.send(completed ? "checked" : "unchecked", habit, date);
            }
            return Api.json(exchange, 200, Map.of("habitId", habit, "date", date.toString(), "completed", completed));
        }
        return Api.error(exchange, 404, "Маршрут не найден");
    }

    private void verifyProfile(UUID id) throws InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(profiles + "/api/profiles/" + id))
                .timeout(Duration.ofSeconds(3)).GET().build();
        int status;
        try {
            status = HTTP.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        } catch (IOException unavailable) {
            throw new Api.RequestError(503, "Сервис профилей недоступен");
        }
        if (status == 404) {
            throw new Api.RequestError(404, "Профиль не найден");
        }
        if (status != 200) {
            throw new Api.RequestError(503, "Сервис профилей недоступен");
        }
    }

    private static UUID profile(HttpExchange exchange) {
        return Api.uuid(exchange.getRequestHeaders().getFirst("X-Profile-Id"), "Передайте X-Profile-Id");
    }

    private static LocalDate week(HttpExchange exchange) {
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null) {
            return LocalDate.now(TIME_ZONE).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        }
        if (!query.matches("week=[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new Api.RequestError(400, "Передайте понедельник в параметре week");
        }
        LocalDate week = date(query.substring("week=".length()));
        if (week.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new Api.RequestError(400, "Неделя должна начинаться с понедельника");
        }
        return week;
    }

    private static LocalDate date(String value) {
        if (value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            try {
                var date = LocalDate.parse(value);
                if (date.getYear() > 0) {
                    return date;
                }
            } catch (DateTimeParseException ignored) {
                // Invalid input is reported as an API error.
            }
        }
        throw new Api.RequestError(400, "Передайте дату в формате ГГГГ-ММ-ДД");
    }
}
