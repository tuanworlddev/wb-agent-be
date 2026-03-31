package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskRequest;
import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskResponse;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.AiOrchestratorService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/copilot")
@RequiredArgsConstructor
public class CopilotController {

    private final AiOrchestratorService aiOrchestratorService;

    @PostMapping("/ask")
    public ResponseEntity<CopilotAskResponse> ask(@AuthenticationPrincipal AuthenticatedUser user,
                                                  @PathVariable Long shopId,
                                                  @Valid @RequestBody CopilotAskRequest request) {
        return ResponseEntity.ok(aiOrchestratorService.askCopilot(user.getId(), shopId, request));
    }
}
