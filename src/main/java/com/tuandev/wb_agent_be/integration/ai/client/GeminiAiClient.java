package com.tuandev.wb_agent_be.integration.ai.client;

public interface GeminiAiClient {

    String generateStructuredAnalysis(String prompt);

    String modelName();
}
