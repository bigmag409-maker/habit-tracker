package ru.habittracker.habits;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import ru.habittracker.common.Api;

final class ActivityClient {
    private record Event(String action, UUID habitId, String date) {}

    private final HttpClient client;
    private final URI endpoint;

    ActivityClient(HttpClient client, String serviceUrl) {
        this.client = client;
        this.endpoint = URI.create(serviceUrl + "/api/events");
    }

    void send(String action, UUID habit, LocalDate date) {
        var event = new Event(action, habit, date == null ? null : date.toString());
        var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(2))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(Api.encode(event)))
                .build();
        try {
            var response = client.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() != 202) {
                System.err.println("activity rejected event: " + response.statusCode());
            }
        } catch (IOException unavailable) {
            System.err.println("activity unavailable for " + action);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
