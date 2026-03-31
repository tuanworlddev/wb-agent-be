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
public class CardsSyncController {

    private final ShopSyncOrchestratorService shopSyncOrchestratorService;

    @PostMapping("/cards")
    public ResponseEntity<String> syncCards(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(defaultValue = "10") int limit,
            @RequestParam(defaultValue = "false") boolean onePage) {
        shopSyncOrchestratorService.enqueueCardsForOwner(user.getId(), shopId, limit, onePage);
        return ResponseEntity.accepted().body("Cards sync queued");
    }
}
