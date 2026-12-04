package ru.habittracker.habits;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import ru.habittracker.common.Database;

final class HabitsRepository {
    private final Database database;

    record Habit(UUID id, String title, String color, int bestStreak, List<String> completedDates) {}

    HabitsRepository(Database database) {
        this.database = database;
    }

    void initialize() throws SQLException {
        try (var db = database.connect(); var sql = db.createStatement()) {
            db.setAutoCommit(false);
            sql.execute("""
                    CREATE TABLE IF NOT EXISTS habits (
                        id uuid PRIMARY KEY,
                        title varchar(80) NOT NULL,
                        profile_id uuid NOT NULL REFERENCES profiles(id),
                        color varchar(10) NOT NULL DEFAULT 'green',
                        created_at timestamptz NOT NULL DEFAULT now()
                    )
                    """);
            sql.execute("CREATE INDEX IF NOT EXISTS habits_profile_idx ON habits(profile_id)");
            sql.execute("""
                    CREATE TABLE IF NOT EXISTS check_ins (
                        habit_id uuid NOT NULL REFERENCES habits(id) ON DELETE CASCADE,
                        day date NOT NULL,
                        PRIMARY KEY (habit_id, day)
                    )
                    """);
            db.commit();
        }
    }

    List<Habit> forWeek(UUID profile, LocalDate week) throws SQLException {
        var habits = new LinkedHashMap<UUID, Habit>();
        try (var db = database.connect(); var query = db.prepareStatement("""
                SELECT h.id, h.title, h.color, c.day, streak.best_streak
                FROM habits h
                CROSS JOIN LATERAL (
                    SELECT COALESCE(MAX(length), 0)::integer AS best_streak
                    FROM (
                        SELECT count(*) AS length
                        FROM (
                            SELECT day - (row_number() OVER (ORDER BY day))::integer AS series
                            FROM check_ins
                            WHERE habit_id = h.id
                        ) days
                        GROUP BY series
                    ) runs
                ) streak
                LEFT JOIN check_ins c ON c.habit_id = h.id AND c.day BETWEEN ? AND ?
                WHERE h.profile_id = ?
                ORDER BY h.created_at, h.id, c.day
                """)) {
            query.setObject(1, week);
            query.setObject(2, week.plusDays(6));
            query.setObject(3, profile);
            try (var rows = query.executeQuery()) {
                while (rows.next()) {
                    UUID id = rows.getObject("id", UUID.class);
                    Habit habit = habits.get(id);
                    if (habit == null) {
                        habit = new Habit(id, rows.getString("title"), rows.getString("color"),
                                rows.getInt("best_streak"), new ArrayList<>());
                        habits.put(id, habit);
                    }
                    LocalDate day = rows.getObject("day", LocalDate.class);
                    if (day != null) {
                        habit.completedDates().add(day.toString());
                    }
                }
            }
        }
        return new ArrayList<>(habits.values());
    }

    Habit create(UUID profile, String title, String color) throws SQLException {
        var habit = new Habit(UUID.randomUUID(), title, color, 0, List.of());
        try (var db = database.connect(); var insert = db.prepareStatement("""
                INSERT INTO habits (id, title, profile_id, color) VALUES (?, ?, ?, ?)
                """)) {
            insert.setObject(1, habit.id());
            insert.setString(2, title);
            insert.setObject(3, profile);
            insert.setString(4, color);
            insert.executeUpdate();
        }
        return habit;
    }

    boolean exists(UUID profile, UUID habit) throws SQLException {
        try (var db = database.connect(); var query = db.prepareStatement("SELECT 1 FROM habits WHERE id = ? AND profile_id = ?")) {
            query.setObject(1, habit);
            query.setObject(2, profile);
            try (var rows = query.executeQuery()) {
                return rows.next();
            }
        }
    }

    boolean setCompleted(UUID habit, LocalDate date, boolean completed) throws SQLException {
        String sql = completed
                ? "INSERT INTO check_ins (habit_id, day) VALUES (?, ?) ON CONFLICT DO NOTHING"
                : "DELETE FROM check_ins WHERE habit_id = ? AND day = ?";
        try (var db = database.connect(); var change = db.prepareStatement(sql)) {
            change.setObject(1, habit);
            change.setObject(2, date);
            return change.executeUpdate() == 1;
        }
    }
}
