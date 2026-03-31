package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityListResponse;
import com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.SeasonalScoringService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/seasonal-opportunities")
@RequiredArgsConstructor
public class SeasonalOpportunityController {

    private final SeasonalScoringService seasonalScoringService;

    @GetMapping
    public ResponseEntity<SeasonalOpportunityListResponse> listSeasonalOpportunities(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) SeasonalOpportunityType type,
            @RequestParam(required = false) Integer minScore,
            @RequestParam(required = false) SeasonalTrendDirection trendDirection,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(defaultValue = "SCORE_DESC") SeasonalOpportunitySort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(seasonalScoringService.listOpportunities(
                user.getId(),
                shopId,
                type,
                minScore,
                trendDirection,
                activeOnly,
                sort,
                page,
                size
        ));
    }
}
