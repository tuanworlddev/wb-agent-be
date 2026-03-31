package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalysisResponse;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest;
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
@RequestMapping("/api/shops/{shopId}/ai")
@RequiredArgsConstructor
public class AiAnalysisController {

    private final AiOrchestratorService aiOrchestratorService;

    @PostMapping("/analyze")
    public ResponseEntity<AiAnalysisResponse> analyzeShop(@AuthenticationPrincipal AuthenticatedUser user,
                                                          @PathVariable Long shopId,
                                                          @Valid @RequestBody AiAnalyzeRequest request) {
        return ResponseEntity.ok(aiOrchestratorService.analyzeShop(user.getId(), shopId, request));
    }
}
