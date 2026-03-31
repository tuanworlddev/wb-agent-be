package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorInsightListResponse;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorInsightSort;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorTargetCreateRequest;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorTargetResponse;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.CompetitorIntelligenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/shops/{shopId}")
@RequiredArgsConstructor
public class CompetitorIntelligenceController {

    private final CompetitorIntelligenceService competitorIntelligenceService;

    @GetMapping("/competitor-targets")
    public ResponseEntity<List<CompetitorTargetResponse>> listTargets(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId) {
        return ResponseEntity.ok(competitorIntelligenceService.listTargets(user.getId(), shopId));
    }

    @PostMapping("/competitor-targets")
    public ResponseEntity<CompetitorTargetResponse> upsertTarget(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestBody CompetitorTargetCreateRequest request) {
        CompetitorIntelligenceService.UpsertTargetResult result = competitorIntelligenceService.upsertTarget(user.getId(), shopId, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.response());
    }

    @DeleteMapping("/competitor-targets/{targetId}")
    public ResponseEntity<Void> deleteTarget(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long targetId) {
        competitorIntelligenceService.deleteTarget(user.getId(), shopId, targetId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/competitor-insights")
    public ResponseEntity<CompetitorInsightListResponse> listInsights(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) Integer minScore,
            @RequestParam(required = false) CompetitorPricePosition pricePosition,
            @RequestParam(required = false) CompetitorStrength contentStrength,
            @RequestParam(defaultValue = "SCORE_DESC") CompetitorInsightSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(competitorIntelligenceService.listInsights(
                user.getId(),
                shopId,
                minScore,
                pricePosition,
                contentStrength,
                sort,
                page,
                size
        ));
    }
}
