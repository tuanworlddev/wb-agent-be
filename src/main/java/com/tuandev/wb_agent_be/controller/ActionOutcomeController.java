package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.outcome.ActionOutcomeListResponse;
import com.tuandev.wb_agent_be.domain.dto.outcome.ActionOutcomeResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.ActionOutcomeService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/shops/{shopId}/action-outcomes")
@RequiredArgsConstructor
public class ActionOutcomeController {

    private final ActionOutcomeService actionOutcomeService;

    @GetMapping
    public ResponseEntity<ActionOutcomeListResponse> listOutcomes(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) Long actionPlanId,
            @RequestParam(required = false) ActionType actionType,
            @RequestParam(required = false) ActionOutcomeEvaluationResult evaluationResult,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(actionOutcomeService.listOutcomes(
                user.getId(),
                shopId,
                actionPlanId,
                actionType,
                evaluationResult,
                dateFrom,
                dateTo,
                page,
                size
        ));
    }

    @GetMapping("/{outcomeId}")
    public ResponseEntity<ActionOutcomeResponse> getOutcome(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long outcomeId) {
        return ResponseEntity.ok(actionOutcomeService.getOutcome(user.getId(), shopId, outcomeId));
    }
}
