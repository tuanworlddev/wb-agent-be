package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.service.AiPromptBuilder;
import com.tuandev.wb_agent_be.service.ControlPlaneService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiPromptBuilderTest {

    private final ControlPlaneService controlPlaneService = mock(ControlPlaneService.class);
    private final AiPromptBuilder aiPromptBuilder = new AiPromptBuilder(new ObjectMapper(), controlPlaneService);

    @Test
    void buildPrompt_includesIntentSchemaAndContextJson() {
        when(controlPlaneService.promptPackVersion()).thenReturn("default-v1");
        String prompt = aiPromptBuilder.buildPrompt(
                AiAnalysisIntent.INVENTORY_HEALTH,
                Map.of(
                        "shop_summary", Map.of("trackedProductCount", 3),
                        "products", List.of(Map.of("nmId", 1002L, "title", "Low Stock Jeans"))
                )
        );

        assertTrue(prompt.contains("INVENTORY_HEALTH"));
        assertTrue(prompt.contains("Prompt Pack: default-v1"));
        assertTrue(prompt.contains("\"key_findings\""));
        assertTrue(prompt.contains("\"suggested_actions\""));
        assertTrue(prompt.contains("\"risk_level\""));
        assertTrue(prompt.contains("Low Stock Jeans"));
        assertTrue(prompt.contains("\"trackedProductCount\" : 3"));
    }
}
