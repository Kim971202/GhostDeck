package com.ghostdeck.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * HTTP client for the one-time device registration flow.
 *
 * POST /api/devices/register  { code, deviceName, osInfo }
 *   → { deviceId, deviceToken }
 */
public class RegistrationClient {

    private static final Logger log = LoggerFactory.getLogger(RegistrationClient.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String baseUrl;
    private final HttpClient http = HttpClient.newHttpClient();

    public RegistrationClient(String wsUrl) {
        // Convert ws:// → http://
        this.baseUrl = wsUrl.replace("ws://", "http://").replace("wss://", "https://");
    }

    public String register(String code, String deviceName, String osInfo) {
        try {
            String body = JSON.writeValueAsString(new RegistrationPayload(code, deviceName, osInfo));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/api/devices/register"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new RuntimeException("Registration failed: HTTP " + response.statusCode() +
                        " — " + response.body());
            }

            JsonNode json = JSON.readTree(response.body());
            String token = json.get("deviceToken").asText();
            log.info("Registered device: id={}", json.get("deviceId").asLong());
            return token;

        } catch (Exception e) {
            throw new RuntimeException("Device registration error: " + e.getMessage(), e);
        }
    }

    private record RegistrationPayload(String code, String deviceName, String osInfo) {}
}
