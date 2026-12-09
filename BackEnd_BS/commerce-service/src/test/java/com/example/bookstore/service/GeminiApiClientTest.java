package com.example.bookstore.service;

import com.example.bookstore.config.AiProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeminiApiClientTest {

    record TestAiProperties(Optional<String> apiKey, String model, String apiUrl,
                            int timeoutSeconds, int maxCatalogBooks) implements AiProperties {
    }

    @Test
    void parseResponseExtractsTrailingModelOutputStepsAndInteractionId() throws Exception {
        AiProperties props = new TestAiProperties(
                Optional.of("test-key"), "gemini-4-hydrogen",
                "https://generativelanguage.googleapis.com/v1/interactions", 20, 30);
        GeminiApiClient client = new GeminiApiClient(props, new ObjectMapper());

        String json = """
                {
                  "id": "int_abc123",
                  "status": "completed",
                  "steps": [
                    {"type": "user_input", "content": [{"type": "text", "text": "Gợi ý sách"}]},
                    {"type": "thought", "signature": "sig", "summary": "Thinking"},
                    {"type": "model_output", "content": [{"type": "text", "text": "{\\"reply\\":\\"Xin chào\\",\\"recommendedBookIds\\":[1]}"}]}
                  ]
                }
                """;

        GeminiApiClient.GeminiInteractionResult result = client.parseResponse(json);

        assertEquals("int_abc123", result.interactionId());
        assertEquals("{\"reply\":\"Xin chào\",\"recommendedBookIds\":[1]}", result.outputText());
    }

    @Test
    void isConfiguredReturnsFalseWhenKeyBlankOrDisabled() {
        GeminiApiClient emptyClient = new GeminiApiClient(
                new TestAiProperties(Optional.empty(), "gemini-4-hydrogen", "https://example.com", 20, 30),
                new ObjectMapper());
        GeminiApiClient disabledClient = new GeminiApiClient(
                new TestAiProperties(Optional.of("disabled"), "gemini-4-hydrogen", "https://example.com", 20, 30),
                new ObjectMapper());
        GeminiApiClient activeClient = new GeminiApiClient(
                new TestAiProperties(Optional.of("AIza-live-key"), "gemini-4-hydrogen", "https://example.com", 20, 30),
                new ObjectMapper());

        assertFalse(emptyClient.isConfigured());
        assertFalse(disabledClient.isConfigured());
        assertTrue(activeClient.isConfigured());
    }
}
