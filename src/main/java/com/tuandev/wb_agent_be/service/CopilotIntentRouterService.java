package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskRequest;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class CopilotIntentRouterService {

    public AiAnalysisIntent resolveIntent(CopilotAskRequest request) {
        if (request.getIntent() != null) {
            if (!request.getIntent().isCopilotIntent()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Copilot endpoint only supports copilot intents");
            }
            return request.getIntent();
        }

        String question = request.getQuestion() == null ? "" : request.getQuestion().toLowerCase(Locale.ROOT);
        if (containsAny(question, "why is this action", "explain this action", "why this action")) {
            return AiAnalysisIntent.EXPLAIN_ACTION;
        }
        if (containsAny(question, "why is this recommendation", "explain this recommendation", "why recommended")) {
            return AiAnalysisIntent.EXPLAIN_RECOMMENDATION;
        }
        if (containsAny(question, "explain this problem", "why is this problem", "why this sku")) {
            return AiAnalysisIntent.EXPLAIN_PROBLEM;
        }
        if (containsAny(question, "fix first", "most urgent", "urgent sku")) {
            return AiAnalysisIntent.WHAT_SHOULD_I_FIX_FIRST;
        }
        if (containsAny(question, "fix today", "priorities today", "top priorities")) {
            return AiAnalysisIntent.TOP_PRIORITIES_TODAY;
        }
        return AiAnalysisIntent.SHOP_HEALTH_SUMMARY;
    }

    private boolean containsAny(String question, String... patterns) {
        for (String pattern : patterns) {
            if (question.contains(pattern)) {
                return true;
            }
        }
        return false;
    }
}
