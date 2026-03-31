package com.tuandev.wb_agent_be.domain.dto.copilot;

public record CopilotLinkedItemResponse(
        Long id,
        String type,
        Long nmId,
        String title,
        String status,
        String summary,
        String suggestedAction,
        String href
) {
}
