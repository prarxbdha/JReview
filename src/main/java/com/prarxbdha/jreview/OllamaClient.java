package com.prarxbdha.jreview;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

/**
 * The only class that talks to Ollama. It sends one review to a local model
 * and returns the label the model picked, as a plain string.
 * Uses Java's built-in HttpClient, so no extra HTTP library is needed.
 */
public class OllamaClient {

    private final ObjectMapper json = new ObjectMapper();
    private final String baseUrl;
    private final String model;

    public OllamaClient(String baseUrl, String model) {
        this.baseUrl = baseUrl;
        this.model = model;
    }

    /** Sends one chat request and returns "VERIFIED", "SPAM" or "TOXIC". */
    public String choose(String instructions, String review) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/api/chat"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(buildRequestBody(instructions, review)))
                .build();

        HttpResponse<String> response;
        try {
            HttpClient http = HttpClient.newHttpClient();
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException("Ollama is unavailable", e);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Ollama answered with HTTP " + response.statusCode());
        }
        return readVerdict(response.body());
    }

    /**
     * The JSON we send. "format" forces the model to answer with exactly
     * {"verdict": "VERIFIED" | "SPAM" | "TOXIC"}; temperature 0 keeps it repeatable.
     */
    String buildRequestBody(String instructions, String review) {
        Map<String, Object> format = Map.of(
                "type", "object",
                "properties", Map.of("verdict", Map.of(
                        "type", "string",
                        "enum", List.of("VERIFIED", "SPAM", "TOXIC"))),
                "required", List.of("verdict"));

        Map<String, Object> body = Map.of(
                "model", model,
                "messages", List.of(
                        Map.of("role", "system", "content", instructions),
                        Map.of("role", "user", "content", review)),
                "stream", false,
                "think", false,
                "format", format,
                "options", Map.of("temperature", 0, "num_ctx", 1024));

        try {
            return json.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Ollama replies {"message":{"content":"{\"verdict\":\"SPAM\"}"}}; we dig out "SPAM". */
    String readVerdict(String responseBody) {
        try {
            String content = json.readTree(responseBody).path("message").path("content").asText();
            JsonNode answer = json.readTree(content);
            String verdict = answer.path("verdict").asText();
            if (verdict.isBlank()) {
                throw new IllegalArgumentException("Ollama answer has no verdict");
            }
            return verdict;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Ollama returned a malformed answer", e);
        }
    }
}
