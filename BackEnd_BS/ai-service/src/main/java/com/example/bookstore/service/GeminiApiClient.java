package com.example.bookstore.service;

import com.example.bookstore.config.AiProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@ApplicationScoped
public class GeminiApiClient {

    private static final Logger LOG = Logger.getLogger(GeminiApiClient.class);
    private static final long PER_ATTEMPT_MAX_MILLIS = 11_000L;
    private static final long FAST_FAILURE_RETRY_THRESHOLD_MILLIS = 5_000L;
    private static final List<String> FALLBACK_MODELS = List.of(
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-4-hydrogen"
    );

    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public GeminiApiClient(AiProperties aiProperties, ObjectMapper objectMapper) {
        this.aiProperties = aiProperties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public record GeminiInteractionResult(String interactionId, String outputText) {
    }

    public boolean isConfigured() {
        return aiProperties.apiKey()
                .map(String::trim)
                .filter(key -> !key.isEmpty() && !"disabled".equalsIgnoreCase(key))
                .isPresent();
    }

    public GeminiInteractionResult createInteraction(String systemInstruction,
                                                     String userInput,
                                                     String previousInteractionId) {
        String apiKey = aiProperties.apiKey()
                .map(String::trim)
                .filter(key -> !key.isEmpty())
                .orElseThrow(() -> new IllegalStateException("GEMINI_API_KEY is not configured"));

        List<String> candidateModels = buildModelFallbackChain(aiProperties.model());
        long totalBudgetMillis = Math.max(15_000L, aiProperties.timeoutSeconds() * 1000L);
        long deadlineNanos = System.nanoTime() + totalBudgetMillis * 1_000_000L;
        GeminiRequestException lastException = null;

        for (int i = 0; i < candidateModels.size(); i++) {
            long remainingMillis = (deadlineNanos - System.nanoTime()) / 1_000_000L;
            if (remainingMillis < 2_500L) {
                LOG.warnf("Total Gemini budget (%dms) exhausted before trying model=%s", totalBudgetMillis, candidateModels.get(i));
                break;
            }

            String model = candidateModels.get(i);
            String interactionToUse = (i == 0) ? previousInteractionId : null;
            int maxAttempts = (i == 0) ? 2 : 1;

            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                long attemptBudgetMillis = Math.min(PER_ATTEMPT_MAX_MILLIS, (deadlineNanos - System.nanoTime()) / 1_000_000L);
                if (attemptBudgetMillis < 2_500L) {
                    break;
                }
                long attemptStartNanos = System.nanoTime();
                try {
                    return sendInteractionRequest(apiKey, model, systemInstruction, userInput, interactionToUse, attemptBudgetMillis);
                } catch (GeminiRequestException ex) {
                    long elapsedMillis = (System.nanoTime() - attemptStartNanos) / 1_000_000L;
                    lastException = ex;
                    if (interactionToUse != null && !interactionToUse.isBlank()
                            && (ex.statusCode == 400 || ex.statusCode == 404)) {
                        long retryBudgetMillis = Math.min(PER_ATTEMPT_MAX_MILLIS, (deadlineNanos - System.nanoTime()) / 1_000_000L);
                        if (retryBudgetMillis >= 2_500L) {
                            LOG.warnf("Retrying model=%s without expired previous_interaction_id=%s", model, interactionToUse);
                            interactionToUse = null;
                            try {
                                return sendInteractionRequest(apiKey, model, systemInstruction, userInput, null, retryBudgetMillis);
                            } catch (GeminiRequestException retryEx) {
                                lastException = retryEx;
                                if (!isTransientFailure(retryEx.statusCode)) {
                                    break;
                                }
                            }
                        }
                    }

                    if (isTransientFailure(ex.statusCode)) {
                        if (attempt < maxAttempts && elapsedMillis < FAST_FAILURE_RETRY_THRESHOLD_MILLIS) {
                            LOG.warnf("Transient HTTP %d from model=%s in %dms; retrying shortly (attempt %d/%d)",
                                    ex.statusCode, model, elapsedMillis, attempt + 1, maxAttempts);
                            sleepQuietly(350L);
                            continue;
                        }
                        if (i + 1 < candidateModels.size()) {
                            LOG.warnf("Model=%s unavailable (HTTP %d after %dms); falling back to %s",
                                    model, ex.statusCode, elapsedMillis, candidateModels.get(i + 1));
                        }
                        break;
                    }
                    throw ex;
                }
            }
        }

        throw lastException != null
                ? lastException
                : new GeminiRequestException(503, "All Gemini models failed");
    }

    private List<String> buildModelFallbackChain(String configuredModel) {
        Set<String> models = new LinkedHashSet<>();
        if (configuredModel != null && !configuredModel.isBlank()) {
            models.add(configuredModel.trim());
        }
        models.addAll(FALLBACK_MODELS);
        return new ArrayList<>(models);
    }

    private boolean isTransientFailure(int statusCode) {
        return statusCode == 429 || statusCode == 500 || statusCode == 502
                || statusCode == 503 || statusCode == 504;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private GeminiInteractionResult sendInteractionRequest(String apiKey,
                                                           String model,
                                                           String systemInstruction,
                                                           String userInput,
                                                           String previousInteractionId,
                                                           long timeoutMillis) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("system_instruction", systemInstruction);
        body.put("input", userInput);
        body.put("store", true);
        body.put("generation_config", Map.of(
                "temperature", 0.8,
                "max_output_tokens", 1200
        ));
        if (previousInteractionId != null && !previousInteractionId.isBlank()) {
            body.put("previous_interaction_id", previousInteractionId.trim());
        }

        try {
            String requestJson = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder(URI.create(aiProperties.apiUrl()))
                    .timeout(Duration.ofMillis(Math.max(3_000L, timeoutMillis)))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                LOG.errorf("Gemini API returned HTTP %d: %s", response.statusCode(), truncate(response.body(), 300));
                throw new GeminiRequestException(response.statusCode(), "Gemini API HTTP " + response.statusCode());
            }

            return parseResponse(response.body());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new GeminiRequestException(503, "Gemini API call interrupted", ex);
        } catch (IOException ex) {
            throw new GeminiRequestException(503, "Failed to call Gemini API", ex);
        }
    }

    GeminiInteractionResult parseResponse(String responseBody) throws IOException {
        JsonNode root = objectMapper.readTree(responseBody);
        String interactionId = textOrNull(root.path("id"));
        String outputText = extractOutputText(root);
        return new GeminiInteractionResult(interactionId, outputText);
    }

    private String extractOutputText(JsonNode root) {
        String directText = textOrNull(root.path("output_text"));
        if (directText != null && !directText.isBlank()) {
            return directText;
        }

        JsonNode steps = root.path("steps");
        if (steps.isArray() && !steps.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = steps.size() - 1; i >= 0; i--) {
                JsonNode step = steps.get(i);
                if (!"model_output".equalsIgnoreCase(step.path("type").asText())) {
                    if (sb.length() > 0) {
                        break;
                    }
                    continue;
                }
                String stepText = extractContentText(step.path("content"));
                if (!stepText.isEmpty()) {
                    if (sb.length() > 0) {
                        sb.insert(0, "\n");
                    }
                    sb.insert(0, stepText);
                }
            }
            if (sb.length() > 0) {
                return sb.toString().trim();
            }
        }

        JsonNode outputs = root.path("outputs");
        if (outputs.isArray()) {
            String outputsText = extractContentText(outputs);
            if (!outputsText.isEmpty()) {
                return outputsText;
            }
        }

        return "";
    }

    private String extractContentText(JsonNode contentArray) {
        if (!contentArray.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : contentArray) {
            String type = part.path("type").asText("");
            if ("text".equalsIgnoreCase(type) || (type.isEmpty() && part.has("text"))) {
                String text = part.path("text").asText("");
                if (!text.isEmpty()) {
                    sb.append(text);
                }
            }
        }
        return sb.toString().trim();
    }

    private String textOrNull(JsonNode node) {
        return node == null || node.isMissingNode() || node.isNull() ? null : node.asText();
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength) + "...";
    }

    public static class GeminiRequestException extends RuntimeException {
        final int statusCode;

        public GeminiRequestException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }

        public GeminiRequestException(int statusCode, String message, Throwable cause) {
            super(message, cause);
            this.statusCode = statusCode;
        }
    }
}
