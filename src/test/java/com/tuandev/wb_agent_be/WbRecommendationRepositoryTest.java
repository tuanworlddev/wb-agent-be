package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class WbRecommendationRepositoryTest {

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;

    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;

    @Autowired
    private WbRecommendationRepository recommendationRepository;

    private WbShopEntity shop;
    private WbAiAnalysisRequestEntity analysisRequest;
    private WbAiRecommendationEntity aiRecommendation;

    @BeforeEach
    void setUp() {
        recommendationRepository.deleteAll();
        aiRecommendationRepository.deleteAll();
        analysisRequestRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("repo-recommendation@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Repo Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(AiAnalysisIntent.AD_CANDIDATES);
        analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
        analysisRequest.setContextJson(java.util.Map.of("products", List.of()));
        analysisRequest.setRequestedAt(OffsetDateTime.parse("2026-03-28T08:00:00Z"));
        analysisRequest.setCompletedAt(OffsetDateTime.parse("2026-03-28T08:01:00Z"));
        analysisRequest = analysisRequestRepository.save(analysisRequest);

        aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setAnalysisRequest(analysisRequest);
        aiRecommendation.setShop(shop);
        aiRecommendation.setModelName("gemini-mock");
        aiRecommendation.setSummary("Promote the winning SKU.");
        aiRecommendation.setKeyFindings(List.of("High conversion"));
        aiRecommendation.setReasons(List.of("Orders are growing"));
        aiRecommendation.setSuggestedActions(List.of("Increase ad spend"));
        aiRecommendation.setRiskLevel(AiRiskLevel.LOW);
        aiRecommendation.setRawResponse(java.util.Map.of("summary", "Promote the winning SKU."));
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-28T08:01:00Z"));
        aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

        saveRecommendation("Critical inventory", RecommendationPriority.CRITICAL, RecommendationStatus.OPEN, AiAnalysisIntent.INVENTORY_HEALTH, OffsetDateTime.parse("2026-03-29T08:00:00Z"));
        saveRecommendation("Ad growth", RecommendationPriority.HIGH, RecommendationStatus.ACKNOWLEDGED, AiAnalysisIntent.AD_CANDIDATES, OffsetDateTime.parse("2026-03-20T08:00:00Z"));
    }

    @Test
    void findByShopId_supportsServiceLevelFilteringInputs() {
        List<WbRecommendationEntity> filtered = recommendationRepository.findByShop_ShopId(shop.getShopId()).stream()
                .filter(recommendation -> recommendation.getStatus() == RecommendationStatus.OPEN)
                .filter(recommendation -> recommendation.getPriority() == RecommendationPriority.CRITICAL)
                .filter(recommendation -> recommendation.getIntent() == AiAnalysisIntent.INVENTORY_HEALTH)
                .filter(recommendation -> !recommendation.getCreatedAt().isBefore(OffsetDateTime.parse("2026-03-28T00:00:00Z")))
                .filter(recommendation -> !recommendation.getCreatedAt().isAfter(OffsetDateTime.parse("2026-03-30T00:00:00Z")))
                .toList();

        assertEquals(1, filtered.size());
        assertEquals("Critical inventory", filtered.getFirst().getTitle());
    }

    @Test
    void findFirstByShopAndDedupeKeyAndStatuses_returnsExistingUnresolvedRecommendation() {
        List<WbRecommendationEntity> recommendations = recommendationRepository.findAll();
        String dedupeKey = recommendations.getFirst().getDedupeKey();

        var match = recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtAsc(
                shop.getShopId(),
                dedupeKey,
                List.of(RecommendationStatus.OPEN, RecommendationStatus.ACKNOWLEDGED)
        );

        assertTrue(match.isPresent());
        assertEquals(dedupeKey, match.get().getDedupeKey());
    }

    private void saveRecommendation(String title,
                                    RecommendationPriority priority,
                                    RecommendationStatus status,
                                    AiAnalysisIntent intent,
                                    OffsetDateTime createdAt) {
        WbRecommendationEntity recommendation = new WbRecommendationEntity();
        recommendation.setShop(shop);
        recommendation.setAnalysisRequest(analysisRequest);
        recommendation.setAiRecommendation(aiRecommendation);
        recommendation.setIntent(intent);
        recommendation.setPriority(priority);
        recommendation.setRiskLevel(priority == RecommendationPriority.CRITICAL ? AiRiskLevel.HIGH : AiRiskLevel.LOW);
        recommendation.setStatus(status);
        recommendation.setTitle(title);
        recommendation.setSummary("Summary for " + title);
        recommendation.setReason("Reason for " + title);
        recommendation.setSuggestedAction("Action for " + title);
        recommendation.setDedupeKey((intent.name() + "-" + title).toLowerCase());
        recommendation.setCreatedAt(createdAt);
        recommendation.setUpdatedAt(createdAt);
        recommendationRepository.save(recommendation);
    }
}
