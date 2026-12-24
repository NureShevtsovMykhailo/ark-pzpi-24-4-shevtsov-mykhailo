package moodtrace.summary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import moodtrace.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Claude API через java.net.http.HttpClient (POST /v1/messages). */
@Component
@ConditionalOnProperty(name = "app.llm.provider", havingValue = "claude")
public class ClaudeLlmClient implements LlmClient {

    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String apiKey;
    private final String model;
    private final String baseUrl;

    public ClaudeLlmClient(ObjectMapper mapper,
                           @Value("${app.llm.api-key:}") String apiKey,
                           @Value("${app.llm.model:claude-sonnet-5-5}") String model,
                           @Value("${app.llm.base-url:https://api.anthropic.com}") String baseUrl) {
        this.mapper = mapper;
        this.apiKey = apiKey;
        this.model = model;
        this.baseUrl = baseUrl;
    }

    @Override
    public String complete(String system, String user) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LLM API key is not configured (app.llm.api-key)");
        }
        try {
            Map<String, Object> body = Map.of(
                    "model", model,
                    "max_tokens", 1500,
                    "system", system,
                    "messages", List.of(Map.of("role", "user", "content", user)));
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/messages"))
                    .timeout(Duration.ofSeconds(60))
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("LLM HTTP " + response.statusCode());
            }
            JsonNode text = mapper.readTree(response.body()).path("content").path(0).path("text");
            if (!text.isTextual()) {
                throw new IllegalStateException("LLM response has no text");
            }
            return text.asText();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("LLM call interrupted", e);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("LLM call failed: " + e.getMessage(), e);
        }
    }

    @Override
    public String modelName() {
        return model;
    }
}
