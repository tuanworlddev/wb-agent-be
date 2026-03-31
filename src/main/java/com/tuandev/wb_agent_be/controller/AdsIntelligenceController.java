package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceListResponse;
import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort;
import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.AdsIntelligenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/ads-intelligence")
@RequiredArgsConstructor
public class AdsIntelligenceController {

    private final AdsIntelligenceService adsIntelligenceService;

    @GetMapping
    public ResponseEntity<AdsIntelligenceListResponse> listAdsIntelligence(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) AdsCandidateType candidateType,
            @RequestParam(required = false) Integer minScore,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(defaultValue = "SCORE_DESC") AdsIntelligenceSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adsIntelligenceService.listIntelligence(
                user.getId(),
                shopId,
                candidateType,
                minScore,
                activeOnly,
                sort,
                page,
                size
        ));
    }
}
