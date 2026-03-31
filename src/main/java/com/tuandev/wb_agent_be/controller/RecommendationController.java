package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.recommendation.RecommendationListResponse;
import com.tuandev.wb_agent_be.domain.dto.recommendation.RecommendationResponse;
import com.tuandev.wb_agent_be.domain.dto.recommendation.RecommendationSort;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationSourceType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.RecommendationService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/shops/{shopId}/recommendations")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping
    public ResponseEntity<RecommendationListResponse> listRecommendations(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) RecommendationStatus status,
            @RequestParam(required = false) RecommendationPriority priority,
            @RequestParam(required = false) AiAnalysisIntent intent,
            @RequestParam(required = false) SkuProblemType problemType,
            @RequestParam(required = false) Long nmId,
            @RequestParam(required = false) RecommendationSourceType sourceType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo,
            @RequestParam(defaultValue = "PRIORITY_DESC") RecommendationSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(recommendationService.listRecommendations(
                user.getId(),
                shopId,
                status,
                priority,
                intent,
                problemType,
                nmId,
                sourceType,
                createdFrom,
                createdTo,
                sort,
                page,
                size
        ));
    }

    @GetMapping("/{recommendationId}")
    public ResponseEntity<RecommendationResponse> getRecommendation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long recommendationId) {
        return ResponseEntity.ok(recommendationService.getRecommendation(user.getId(), shopId, recommendationId));
    }

    @PatchMapping("/{recommendationId}/acknowledge")
    public ResponseEntity<RecommendationResponse> acknowledgeRecommendation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long recommendationId) {
        return ResponseEntity.ok(recommendationService.acknowledgeRecommendation(user.getId(), shopId, recommendationId));
    }

    @PatchMapping("/{recommendationId}/dismiss")
    public ResponseEntity<RecommendationResponse> dismissRecommendation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long recommendationId) {
        return ResponseEntity.ok(recommendationService.dismissRecommendation(user.getId(), shopId, recommendationId));
    }

    @PatchMapping("/{recommendationId}/complete")
    public ResponseEntity<RecommendationResponse> completeRecommendation(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long recommendationId) {
        return ResponseEntity.ok(recommendationService.completeRecommendation(user.getId(), shopId, recommendationId));
    }
}
