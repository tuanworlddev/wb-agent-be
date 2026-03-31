package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.strategy.StrategyListResponse;
import com.tuandev.wb_agent_be.domain.dto.strategy.StrategyResponse;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyTimeHorizon;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.StrategyEngineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/strategies")
@RequiredArgsConstructor
public class StrategyController {

    private final StrategyEngineService strategyEngineService;

    @GetMapping
    public ResponseEntity<StrategyListResponse> listStrategies(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) StrategyType strategyType,
            @RequestParam(required = false) StrategyStatus status,
            @RequestParam(required = false) StrategyTimeHorizon timeHorizon) {
        return ResponseEntity.ok(strategyEngineService.listStrategies(user.getId(), shopId, strategyType, status, timeHorizon));
    }

    @GetMapping("/{strategyId}")
    public ResponseEntity<StrategyResponse> getStrategy(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long strategyId) {
        return ResponseEntity.ok(strategyEngineService.getStrategy(user.getId(), shopId, strategyId));
    }

    @PostMapping("/generate")
    public ResponseEntity<StrategyListResponse> generateStrategies(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId) {
        return ResponseEntity.ok(strategyEngineService.generateStrategies(user.getId(), shopId));
    }
}
