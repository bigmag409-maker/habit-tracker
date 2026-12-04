package ru.habittracker.activity;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import ru.habittracker.common.Api;

public final class ActivityService {
    record Event(String action, String habitId, String date) {}

    public static void main(String[] args) throws IOException {
        Api.start("activity", 8083, ActivityService::handle);
    }

    private static int handle(HttpExchange exchange) throws IOException {
        if (Api.route(exchange, "GET", "/health")) {
            return Api.health(exchange, "activity");
        }
        if (!Api.route(exchange, "POST", "/api/events")) {
            return Api.error(exchange, 404, "Маршрут не найден");
        }

        var event = Api.body(exchange, Event.class);
        var habitId = Api.uuid(event.habitId(), "Неверный ID привычки");
        String action = event.action();
        if ("created".equals(action)) {
            System.out.printf("event action=created habit=%s%n", habitId);
        } else if ("checked".equals(action) || "unchecked".equals(action)) {
            if (event.date() == null) {
                return Api.error(exchange, 400, "Неверная дата");
            }
            try {
                System.out.printf("event action=%s habit=%s date=%s%n", action, habitId, LocalDate.parse(event.date()));
            } catch (DateTimeParseException invalid) {
                return Api.error(exchange, 400, "Неверная дата");
            }
        } else {
            return Api.error(exchange, 400, "Неизвестный тип события");
        }
        return Api.json(exchange, 202, Map.of("accepted", true));
    }
}
