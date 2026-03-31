package com.tuandev.wb_agent_be.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class AiPromptBuilder {

    private final ObjectMapper objectMapper;
    private final ControlPlaneService controlPlaneService;

    public String buildPrompt(AiAnalysisIntent intent, Map<String, Object> contextJson) {
        return buildPrompt(intent, contextJson, null);
    }

    public String buildPrompt(AiAnalysisIntent intent, Map<String, Object> contextJson, String sellerQuestion) {
        if (intent.isCopilotIntent()) {
            return """
                    You are the Wildberries AI Seller Copilot.
                    Answer only from the provided structured shop-scoped JSON context.
                    AI is not the source of truth. Do not invent data, do not mention database tables, and do not suggest direct Wildberries writes.
                    Keep the answer operational, concise, and grounded in the context.
                    If context is incomplete, say so explicitly in the reasons.

                    Prompt Pack: %s
                    Intent: %s
                    Seller Question: %s

                    Return valid JSON only with this exact shape:
                    {
                      "summary": "short operational summary",
                      "key_findings": ["top issue 1", "top issue 2"],
                      "reasons": ["why this matters 1", "why this matters 2"],
                      "suggested_actions": ["next action 1", "next action 2"],
                      "risk_level": "LOW" | "MEDIUM" | "HIGH"
                    }

                    Safety rules:
                    - answer only from the provided context
                    - prefer explicit SKU problems, recommendations, and action plans over general advice
                    - explain why something is urgent or not urgent
                    - do not propose risky autonomous execution
                    - keep suggested actions aligned with the existing safe action system

                    Context JSON:
                    %s
                    """.formatted(
                    controlPlaneService.promptPackVersion(),
                    intent.name(),
                    sellerQuestion == null ? "" : sellerQuestion,
                    writeJson(contextJson)
            );
        }

        return """
                You are the Wildberries AI Seller Copilot analyst.
                Analyze only the provided shop-scoped JSON context.
                Never invent data, never mention database tables, and never suggest automatic destructive actions.
                If the data is incomplete, say so explicitly in the reasons.

                Prompt Pack: %s
                Intent: %s

                Return valid JSON only with this exact shape:
                {
                  "summary": "short executive summary",
                  "key_findings": ["finding 1", "finding 2"],
                  "reasons": ["reason 1", "reason 2"],
                  "suggested_actions": ["action 1", "action 2"],
                  "risk_level": "LOW" | "MEDIUM" | "HIGH"
                }

                Safety rules:
                - do not recommend aggressive ads for products with low stock
                - do not recommend destructive inventory actions
                - highlight data gaps when analytics coverage is limited
                - keep recommendations specific and operational

                Context JSON:
                %s
                """.formatted(controlPlaneService.promptPackVersion(), intent.name(), writeJson(contextJson));
    }

    private String writeJson(Map<String, Object> contextJson) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(contextJson);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize AI context", ex);
        }
    }
}
