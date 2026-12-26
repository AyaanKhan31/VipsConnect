package com.vips.vipsconnect.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Talks to Google's Gemini. The key stays on the server and never reaches the phone. */
@Service
public class AiService {

    /** One message in a conversation. */
    public record Message(boolean fromUser, String text) {
    }

    private static final Logger log = LoggerFactory.getLogger(AiService.class);
    private static final int CALLS_PER_MINUTE = 8;

    private final String apiKey;
    private final String model;
    private final String backupModel;
    private final String baseUrl;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final Map<String, Deque<Long>> recentCalls = new ConcurrentHashMap<>();

    public AiService(
            @Value("${GEMINI_API_KEY:}") String apiKey,
            @Value("${GEMINI_MODEL:gemini-3.8-flash}") String model,
            @Value("${GEMINI_BACKUP_MODEL:gemini-3.5-flash-lite}") String backupModel,
            @Value("${GEMINI_URL:https://generativelanguage.googleapis.com/v1beta/models/}") String baseUrl,
            ObjectMapper json) {
        this.apiKey = apiKey.trim();
        this.model = model;
        this.backupModel = backupModel;
        this.baseUrl = baseUrl;
        this.json = json;
    }

    /** Stops one person from using up the free quota that everyone shares. */
    public boolean mayCall(String email) {
        long now = System.currentTimeMillis();
        Deque<Long> times = recentCalls.computeIfAbsent(email, key -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() > 60_000) {
                times.removeFirst();
            }
            if (times.size() >= CALLS_PER_MINUTE) {
                return false;
            }
            times.addLast(now);
            return true;
        }
    }

    /** Returns the answer, or empty when Gemini could not be used. */
    public Optional<String> write(String rules, String text) {
        return write(rules, List.of(new Message(true, text)));
    }

    public Optional<String> write(String rules, List<Message> conversation) {
        if (apiKey.isEmpty()) {
            log.warn("GEMINI_API_KEY is not set, so the AI features are off");
            return Optional.empty();
        }
        Optional<String> answer = call(model, true, rules, conversation);
        // The main model can be busy or out of free quota. Try a second one.
        return answer.isPresent() ? answer : call(backupModel, false, rules, conversation);
    }

    private Optional<String> call(String modelName, boolean lowThinking, String rules, List<Message> conversation) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + modelName + ":generateContent"))
                    .timeout(Duration.ofSeconds(25))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(
                            json.writeValueAsString(body(lowThinking, rules, conversation))))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warn("{} answered {}: {}", modelName, response.statusCode(), shorten(response.body()));
                return Optional.empty();
            }
            return textFrom(json.readTree(response.body()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (IOException e) {
            log.warn("{} could not be reached: {}", modelName, e.toString());
            return Optional.empty();
        }
    }

    private Map<String, Object> body(boolean lowThinking, String rules, List<Message> conversation) {
        List<Object> contents = new ArrayList<>();
        for (Message message : conversation) {
            contents.add(Map.of(
                    "role", message.fromUser() ? "user" : "model",
                    "parts", List.of(Map.of("text", message.text()))));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", rules))));
        body.put("contents", contents);
        if (lowThinking) {
            // These are short, simple texts, so a fast answer matters more.
            body.put("generationConfig", Map.of("thinkingConfig", Map.of("thinkingLevel", "low")));
        }
        return body;
    }

    private Optional<String> textFrom(JsonNode response) {
        StringBuilder text = new StringBuilder();
        for (JsonNode part : response.path("candidates").path(0).path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asText(""));
            }
        }
        String answer = text.toString().trim();
        return answer.isEmpty() ? Optional.empty() : Optional.of(answer);
    }

    private static String shorten(String text) {
        return text.length() > 300 ? text.substring(0, 300) : text;
    }
}
