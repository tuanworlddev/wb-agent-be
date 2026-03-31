package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskRequest;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CopilotIntentRouterServiceTest {

    private final CopilotIntentRouterService service = new CopilotIntentRouterService();

    @Test
    void resolveIntent_prefersExplicitCopilotIntent() {
        CopilotAskRequest request = new CopilotAskRequest();
        request.setQuestion("Summarize my shop health");
        request.setIntent(AiAnalysisIntent.SHOP_HEALTH_SUMMARY);

        assertEquals(AiAnalysisIntent.SHOP_HEALTH_SUMMARY, service.resolveIntent(request));
    }

    @Test
    void resolveIntent_rejectsAnalysisIntentOnCopilotEndpoint() {
        CopilotAskRequest request = new CopilotAskRequest();
        request.setQuestion("Summarize my shop health");
        request.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);

        assertThrows(ResponseStatusException.class, () -> service.resolveIntent(request));
    }

    @Test
    void resolveIntent_routesExplainActionQuestion() {
        CopilotAskRequest request = new CopilotAskRequest();
        request.setQuestion("Why is this action recommended?");

        assertEquals(AiAnalysisIntent.EXPLAIN_ACTION, service.resolveIntent(request));
    }

    @Test
    void resolveIntent_routesFixFirstQuestion() {
        CopilotAskRequest request = new CopilotAskRequest();
        request.setQuestion("Which SKU is most urgent and what should I fix first?");

        assertEquals(AiAnalysisIntent.WHAT_SHOULD_I_FIX_FIRST, service.resolveIntent(request));
    }
}
