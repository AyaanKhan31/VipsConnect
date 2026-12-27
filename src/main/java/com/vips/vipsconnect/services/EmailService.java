package com.vips.vipsconnect.services;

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
import java.util.List;
import java.util.Map;

/**
 * Sends emails through Brevo's web API. Render's free plan blocks the normal
 * email ports, so Spring's own mail sender would not work there.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final String apiKey;
    private final String from;
    private final String url;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public EmailService(
            @Value("${BREVO_API_KEY:}") String apiKey,
            @Value("${EMAIL_FROM:}") String from,
            @Value("${BREVO_URL:https://api.brevo.com/v3/smtp/email}") String url,
            ObjectMapper json) {
        this.apiKey = apiKey.trim();
        this.from = from.trim();
        this.url = url;
        this.json = json;
    }

    public boolean isReady() {
        return !apiKey.isEmpty() && !from.isEmpty();
    }

    /** Returns true when Brevo accepted the email. */
    public boolean send(String to, String subject, String text) {
        try {
            String body = json.writeValueAsString(Map.of(
                    "sender", Map.of("name", "VIPS Connect", "email", from),
                    "to", List.of(Map.of("email", to)),
                    "subject", subject,
                    "textContent", text));
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header("api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 == 2) {
                return true;
            }
            String reason = response.body();
            log.warn("Brevo answered {}: {}", response.statusCode(),
                    reason.length() > 300 ? reason.substring(0, 300) : reason);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            log.warn("Brevo could not be reached: {}", e.toString());
        }
        return false;
    }
}
