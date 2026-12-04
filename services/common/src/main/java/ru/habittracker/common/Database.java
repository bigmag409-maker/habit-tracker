package ru.habittracker.common;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class Database {
    private final String url;
    private final String user;
    private final String password;

    public Database() throws IOException {
        url = required("JDBC_URL");
        user = required("POSTGRES_USER");
        password = Files.readString(Path.of(required("POSTGRES_PASSWORD_FILE"))).strip();
    }

    public Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    private static String required(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Отсутствует переменная " + key);
        }
        return value;
    }
}
