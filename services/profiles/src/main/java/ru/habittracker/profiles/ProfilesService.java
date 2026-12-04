package ru.habittracker.profiles;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.sql.SQLException;
import java.util.UUID;
import ru.habittracker.common.Api;
import ru.habittracker.common.Database;

public final class ProfilesService {
    private final Database database;

    record NewProfile(String name) {}
    record Profile(UUID id, String name) {}

    private ProfilesService(Database database) {
        this.database = database;
    }

    public static void main(String[] args) throws IOException, SQLException {
        var database = new Database();
        try (var db = database.connect(); var sql = db.createStatement()) {
            sql.execute("""
                    CREATE TABLE IF NOT EXISTS profiles (
                        id uuid PRIMARY KEY,
                        name varchar(60) NOT NULL
                    )
                    """);
        }
        var service = new ProfilesService(database);
        Api.start("profiles", 8081, service::handle);
    }

    private int handle(HttpExchange exchange) throws IOException, SQLException {
        String path = exchange.getRequestURI().getPath();
        try (var db = database.connect()) {
            if (Api.route(exchange, "GET", "/health")) {
                return Api.health(exchange, "profiles");
            }
            if (Api.route(exchange, "POST", "/api/profiles")) {
                var input = Api.body(exchange, NewProfile.class);
                String name = Api.text(input.name(), 60, "Имя должно содержать от 1 до 60 символов");
                var profile = new Profile(UUID.randomUUID(), name);
                try (var insert = db.prepareStatement("INSERT INTO profiles (id, name) VALUES (?, ?)")) {
                    insert.setObject(1, profile.id());
                    insert.setString(2, profile.name());
                    insert.executeUpdate();
                }
                return Api.json(exchange, 201, profile);
            }
            if (exchange.getRequestMethod().equals("GET") && path.matches("/api/profiles/[^/]+")) {
                var id = Api.uuid(path.substring("/api/profiles/".length()), "Неверный ID профиля");
                try (var query = db.prepareStatement("SELECT name FROM profiles WHERE id = ?")) {
                    query.setObject(1, id);
                    try (var rows = query.executeQuery()) {
                        if (rows.next()) {
                            return Api.json(exchange, 200, new Profile(id, rows.getString(1)));
                        }
                    }
                }
                return Api.error(exchange, 404, "Профиль не найден");
            }
        }
        return Api.error(exchange, 404, "Маршрут не найден");
    }
}
