package com.conductor.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * PATTERN: Adapter.
 * Converts our LLMRequest/LLMResponse into OpenAI's Chat Completions JSON and back.
 */
public class OpenAIAdapter implements LLMClient {
    public static final String DEFAULT_URL = "https://api.openai.com/v1/chat/completions";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String apiKey, model, url;
    private final HttpClient http;

    public OpenAIAdapter(String apiKey, String model, String url) {
        this.apiKey = apiKey; this.model = model; this.url = url;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    @Override
    public LLMResponse complete(LLMRequest r) {
        ObjectNode body = JSON.createObjectNode();
        body.put("model", model);
        body.put("max_completion_tokens", 1000);            // cost cap per call
        ArrayNode msgs = body.putArray("messages");
        msgs.addObject().put("role", "system").put("content", r.systemPrompt());
        ObjectNode user = msgs.addObject().put("role", "user");
        if (r.images() == null || r.images().isEmpty()) {
            user.put("content", r.userPrompt());
        } else {
            ArrayNode parts = user.putArray("content");
            parts.addObject().put("type", "text").put("text", r.userPrompt());
            for (ImageData img : r.images()) {
                parts.addObject().put("type", "image_url").putObject("image_url")
                        .put("url", "data:" + img.mediaType() + ";base64," + img.data());
            }
        }
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                throw new IllegalStateException("OpenAI API error " + res.statusCode() + ": " + shorten(res.body()));
            }
            JsonNode j = JSON.readTree(res.body());
            String text = j.path("choices").path(0).path("message").path("content").asText();
            JsonNode u = j.path("usage");
            return new LLMResponse(text, u.path("prompt_tokens").asInt(), u.path("completion_tokens").asInt());
        } catch (IOException e) {
            throw new IllegalStateException("OpenAI request failed: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("OpenAI request interrupted", e);
        }
    }

    private static String shorten(String s) { return s.length() > 200 ? s.substring(0, 200) + "..." : s; }
}
