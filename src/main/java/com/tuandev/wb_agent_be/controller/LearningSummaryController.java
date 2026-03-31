package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.learning.LearningSummaryListResponse;
import com.tuandev.wb_agent_be.domain.entity.LearningScopeType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.LearningSummaryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/learning-summary")
@RequiredArgsConstructor
public class LearningSummaryController {

    private final LearningSummaryService learningSummaryService;

    @GetMapping
    public ResponseEntity<LearningSummaryListResponse> listLearningSummary(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) String scopeKey,
            @RequestParam(required = false) Double minSuccessRate,
            @RequestParam(required = false) Double maxNegativeRate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(learningSummaryService.listSummaries(
                user.getId(),
                shopId,
                null,
                scopeKey,
                minSuccessRate,
                maxNegativeRate,
                page,
                size
        ));
    }

    @GetMapping("/{scopeType}")
    public ResponseEntity<LearningSummaryListResponse> listLearningSummaryByScope(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable LearningScopeType scopeType,
            @RequestParam(required = false) String scopeKey,
            @RequestParam(required = false) Double minSuccessRate,
            @RequestParam(required = false) Double maxNegativeRate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(learningSummaryService.listSummaries(
                user.getId(),
                shopId,
                scopeType,
                scopeKey,
                minSuccessRate,
                maxNegativeRate,
                page,
                size
        ));
    }
}
