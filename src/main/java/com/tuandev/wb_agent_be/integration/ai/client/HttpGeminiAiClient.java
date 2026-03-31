package com.tuandev.wb_agent_be.integration.ai.client;

import com.tuandev.wb_agent_be.service.ControlPlaneService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class HttpGeminiAiClient implements GeminiAiClient {

    @Qualifier("geminiWebClient")
    private final WebClient geminiWebClient;

    @Value("${gemini.api-key:${GEMINI_API_KEY:}}")
    private String geminiApiKey;

    @Value("${gemini.model:gemini-2.5-flash}")
    private String modelName;

    private final ControlPlaneService controlPlaneService;

    @Override
    public String generateStructuredAnalysis(String prompt) {
        String provider = controlPlaneService.activeAiProvider();
        if (!"GEMINI".equalsIgnoreCase(provider)) {
            throw new IllegalStateException("Configured AI provider is not supported by this runtime: " + provider);
        }
        if (geminiApiKey == null || geminiApiKey.isBlank()) {
            throw new IllegalStateException("Gemini API key is not configured");
        }
        String activeModel = controlPlaneService.activeAiModel(modelName);

        Map<String, Object> request = Map.of(
                "contents", List.of(Map.of(
                        "parts", List.of(Map.of("text", prompt))
                )),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0.2
                )
        );

        Map<String, Object> response = geminiWebClient.post()
                .uri(uriBuilder -> uriBuilder
                        .path("/v1beta/models/{model}:generateContent")
                        .build(activeModel))
                .header("x-goog-api-key", geminiApiKey)
                .bodyValue(request)
                .retrieve()
                .onStatus(HttpStatusCode::isError, clientResponse -> clientResponse.bodyToMono(String.class)
                        .map(body -> new IllegalStateException("Gemini request failed: " + body)))
                .bodyToMono(Map.class)
                .block();

        return extractText(response);
    }

    @Override
    public String modelName() {
        return controlPlaneService.activeAiModel(modelName);
    }

    @SuppressWarnings("unchecked")
    private String extractText(Map<String, Object> response) {
        if (response == null) {
            throw new IllegalStateException("Gemini response was empty");
        }

        List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.get("candidates");
        if (candidates == null || candidates.isEmpty()) {
            throw new IllegalStateException("Gemini response did not include candidates");
        }

        Map<String, Object> content = (Map<String, Object>) candidates.getFirst().get("content");
        if (content == null) {
            throw new IllegalStateException("Gemini response did not include content");
        }

        List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
        if (parts == null || parts.isEmpty()) {
            throw new IllegalStateException("Gemini response did not include parts");
        }

        Object text = parts.getFirst().get("text");
        if (!(text instanceof String value) || value.isBlank()) {
            throw new IllegalStateException("Gemini response did not include text");
        }
        return value;
    }
}
