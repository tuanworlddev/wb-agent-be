package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.ShopSyncOrchestratorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/sync")
@RequiredArgsConstructor
public class AnalyticsSyncController {

    private final ShopSyncOrchestratorService shopSyncOrchestratorService;

    @PostMapping("/analytics")
    public ResponseEntity<String> syncAnalytics(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "30") int periodDays,
            @RequestParam(defaultValue = "false") boolean onePage) {
        shopSyncOrchestratorService.enqueueAnalyticsForOwner(user.getId(), shopId, limit, periodDays, onePage);
        return ResponseEntity.accepted().body("Analytics sync queued");
    }
}
