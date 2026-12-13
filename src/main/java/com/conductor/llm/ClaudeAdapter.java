package com.conductor.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * PATTERN: Adapter.
 * Converts our LLMRequest/LLMResponse into Anthropic's Messages API JSON and back,
 * so the agents never see vendor-specific formats.
 */
public class ClaudeAdapter implements LLMClient {
    public static final String DEFAULT_URL = "https://api.anthropic.com/v1/messages";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String apiKey, model, url;
    private final HttpClient http;

    public ClaudeAdapter(String apiKey, String model, String url) {
        this.apiKey = apiKey; this.model = model; this.url = url;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    @Override
    public LLMResponse complete(LLMRequest r) {
        ObjectNode body = JSON.createObjectNode();
        body.put("model", model);
        body.put("max_tokens", 1000);                       // cost cap per call
        body.put("system", r.systemPrompt());
        var user = body.putArray("messages").addObject().put("role", "user");
        if (r.images() == null || r.images().isEmpty()) {
            user.put("content", r.userPrompt());
        } else {                                              // pictures first, then the text
            var parts = user.putArray("content");
            for (ImageData img : r.images()) {
                ObjectNode src = parts.addObject().put("type", "image").putObject("source");
                src.put("type", "base64").put("media_type", img.mediaType()).put("data", img.data());
            }
            parts.addObject().put("type", "text").put("text", r.userPrompt());
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .header("content-type", "application/json")
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                throw new IllegalStateException("Claude API error " + res.statusCode() + ": " + shorten(res.body()));
            }
            JsonNode j = JSON.readTree(res.body());
            String text = j.path("content").path(0).path("text").asText();
            JsonNode u = j.path("usage");
            return new LLMResponse(text, u.path("input_tokens").asInt(), u.path("output_tokens").asInt());
        } catch (IOException e) {
            throw new IllegalStateException("Claude request failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Claude request interrupted", e);
        }
    }

    private static String shorten(String s) { return s.length() > 200 ? s.substring(0, 200) + "..." : s; }
}
