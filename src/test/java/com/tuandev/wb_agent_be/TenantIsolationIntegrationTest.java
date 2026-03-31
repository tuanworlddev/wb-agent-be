package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorTargetEntity;
import com.tuandev.wb_agent_be.domain.entity.WbLearningSummaryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorTargetRepository;
import com.tuandev.wb_agent_be.domain.repository.WbLearningSummaryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSkuProblemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.integration.ai.client.GeminiAiClient;
import com.tuandev.wb_agent_be.integration.wb.client.WbPublicCompetitorClient;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TenantIsolationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private WbActionPlanRepository actionPlanRepository;
    @Autowired
    private WbActionOutcomeRepository actionOutcomeRepository;
    @Autowired
    private WbLearningSummaryRepository learningSummaryRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbCompetitorTargetRepository competitorTargetRepository;

    @Autowired
    private WbStrategyRepository strategyRepository;
    @Autowired
    private WbSkuProblemRepository skuProblemRepository;

    @MockitoBean
    private com.tuandev.wb_agent_be.integration.wb.client.WbApiClient wbApiClient;

    @MockitoBean
    private com.tuandev.wb_agent_be.service.ShopSyncLockService syncLockService;

    @MockitoBean
    private com.tuandev.wb_agent_be.service.WbShopRateLimiterService rateLimiterService;

    @MockitoBean
    private com.tuandev.wb_agent_be.service.WbCredentialsCryptoService credentialsCryptoService;

    @MockitoBean
    private GeminiAiClient geminiAiClient;

    @MockitoBean
    private WbPublicCompetitorClient publicCompetitorClient;

    private String sellerAToken;
    private WbShopEntity sellerBShop;
    private WbActionPlanEntity sellerBActionPlan;
    private WbActionOutcomeEntity sellerBOutcome;
    private WbLearningSummaryEntity sellerBLearningSummary;
    private WbCompetitorTargetEntity sellerBCompetitorTarget;
    private WbStrategyEntity sellerBStrategy;
    private WbSkuProblemEntity sellerBSkuProblem;

    @BeforeEach
    void setUp() {
        actionOutcomeRepository.deleteAll();
        learningSummaryRepository.deleteAll();
        actionPlanRepository.deleteAll();
        strategyRepository.deleteAll();
        skuProblemRepository.deleteAll();
        competitorTargetRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity sellerA = saveUser("seller-a@test.com");
        WbUserEntity sellerB = saveUser("seller-b@test.com");

        shopRepository.save(WbShopEntity.builder()
                .user(sellerA)
                .name("Seller A Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        sellerBShop = shopRepository.save(WbShopEntity.builder()
                .user(sellerB)
                .name("Seller B Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        sellerBActionPlan = actionPlanRepository.save(actionPlan(sellerBShop));
        sellerBOutcome = new WbActionOutcomeEntity();
        sellerBOutcome.setActionPlan(sellerBActionPlan);
        sellerBOutcome.setShop(sellerBShop);
        sellerBOutcome.setActionType(ActionType.REFRESH_SYNC);
        sellerBOutcome.setBeforeMetrics(java.util.Map.of("sync", java.util.Map.of("staleDomains", java.util.List.of("analytics"))));
        sellerBOutcome.setAfterMetrics(java.util.Map.of("sync", java.util.Map.of("staleDomains", java.util.List.of())));
        sellerBOutcome.setDeltaMetrics(java.util.Map.of("beforeStaleDomains", java.util.List.of("analytics"), "afterStaleDomains", java.util.List.of()));
        sellerBOutcome.setEvaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
        sellerBOutcome.setEvaluationReason("Refresh improved freshness");
        sellerBOutcome.setMeasuredFrom(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        sellerBOutcome.setMeasuredTo(java.time.OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        sellerBOutcome.setEvaluatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        sellerBOutcome.setCreatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        sellerBOutcome = actionOutcomeRepository.save(sellerBOutcome);
        sellerBLearningSummary = new WbLearningSummaryEntity();
        sellerBLearningSummary.setShop(sellerBShop);
        sellerBLearningSummary.setScopeType(com.tuandev.wb_agent_be.domain.entity.LearningScopeType.ACTION_TYPE);
        sellerBLearningSummary.setScopeKey(ActionType.REFRESH_SYNC.name());
        sellerBLearningSummary.setSuccessCount(1);
        sellerBLearningSummary.setNoEffectCount(0);
        sellerBLearningSummary.setNegativeCount(0);
        sellerBLearningSummary.setInconclusiveCount(0);
        sellerBLearningSummary.setSuccessRate(1.0D);
        sellerBLearningSummary.setNegativeRate(0.0D);
        sellerBLearningSummary.setAvgDeltaSummary(java.util.Map.of("avgDeltaOpenCount", 3.0D));
        sellerBLearningSummary.setLastEvaluatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        sellerBLearningSummary.setUpdatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        sellerBLearningSummary = learningSummaryRepository.save(sellerBLearningSummary);
        WbCardEntity sellerBCard = new WbCardEntity();
        sellerBCard.setShop(sellerBShop);
        sellerBCard.setNmId(88001L);
        sellerBCard.setImtId(99001L);
        sellerBCard.setTitle("Seller B Card");
        sellerBCard.setIsActive(true);
        sellerBCard = cardRepository.save(sellerBCard);

        sellerBCompetitorTarget = new WbCompetitorTargetEntity();
        sellerBCompetitorTarget.setShop(sellerBShop);
        sellerBCompetitorTarget.setSellerCard(sellerBCard);
        sellerBCompetitorTarget.setSellerNmId(sellerBCard.getNmId());
        sellerBCompetitorTarget.setCompetitorNmId(77777L);
        sellerBCompetitorTarget.setCompetitorUrl("https://www.wildberries.ru/catalog/77777/detail.aspx");
        sellerBCompetitorTarget.setKeywordLabel("coat");
        sellerBCompetitorTarget.setIsActive(true);
        sellerBCompetitorTarget.setCreatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        sellerBCompetitorTarget.setUpdatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        sellerBCompetitorTarget = competitorTargetRepository.save(sellerBCompetitorTarget);

        sellerBStrategy = new WbStrategyEntity();
        sellerBStrategy.setShop(sellerBShop);
        sellerBStrategy.setStrategyType(com.tuandev.wb_agent_be.domain.entity.StrategyType.RECOVERY);
        sellerBStrategy.setTitle("Seller B recovery");
        sellerBStrategy.setSummary("Summary");
        sellerBStrategy.setPriorityScore(80);
        sellerBStrategy.setRiskLevel(ActionPlanRiskLevel.HIGH);
        sellerBStrategy.setTimeHorizon(com.tuandev.wb_agent_be.domain.entity.StrategyTimeHorizon.SHORT);
        sellerBStrategy.setFocusProducts(java.util.List.of(java.util.Map.of("card_id", sellerBCard.getId(), "nm_id", sellerBCard.getNmId())));
        sellerBStrategy.setSupportingSignals(java.util.Map.of("inventoryRiskCount", 1));
        sellerBStrategy.setStatus(com.tuandev.wb_agent_be.domain.entity.StrategyStatus.ACTIVE);
        sellerBStrategy.setCreatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        sellerBStrategy.setUpdatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        sellerBStrategy = strategyRepository.save(sellerBStrategy);

        sellerBSkuProblem = new WbSkuProblemEntity();
        sellerBSkuProblem.setShop(sellerBShop);
        sellerBSkuProblem.setCard(sellerBCard);
        sellerBSkuProblem.setNmId(sellerBCard.getNmId());
        sellerBSkuProblem.setProblemType(SkuProblemType.OUT_OF_STOCK_RISK);
        sellerBSkuProblem.setSeverity(SkuProblemSeverity.HIGH);
        sellerBSkuProblem.setScore(81);
        sellerBSkuProblem.setTitle("Seller B stock risk");
        sellerBSkuProblem.setSummary("Summary");
        sellerBSkuProblem.setReason("Low stock");
        sellerBSkuProblem.setSuggestedAction("REFRESH_SYNC");
        sellerBSkuProblem.setSignals(java.util.Map.of("totalUnits", 1));
        sellerBSkuProblem.setStatus(SkuProblemStatus.OPEN);
        sellerBSkuProblem.setFirstDetectedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        sellerBSkuProblem.setLastDetectedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        sellerBSkuProblem.setCreatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        sellerBSkuProblem.setUpdatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        sellerBSkuProblem = skuProblemRepository.save(sellerBSkuProblem);

        sellerAToken = jwtUtils.generateJwtToken(sellerA.getEmail(), sellerA.getUserId(), sellerA.getRole().name());
    }

    @Test
    void sellerCannotListOtherSellerShops() throws Exception {
        mockMvc.perform(get("/api/shops")
                        .header("Authorization", "Bearer " + sellerAToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Seller A Shop"));
    }

    @Test
    void sellerCannotTriggerSyncForOtherSellerShop() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/sync/cards", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotTriggerStockSyncForOtherSellerShop() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/sync/stocks", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotTriggerAnalyticsSyncForOtherSellerShop() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/sync/analytics", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotReadOtherSellerSyncOverview() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/sync/status", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotTriggerOtherSellerPageRefresh() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/sync/refresh", sellerBShop.getShopId())
                        .param("scope", "dashboard")
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotAnalyzeOtherSellerShopData() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/ai/analyze", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"intent":"INVENTORY_HEALTH"}
                                """))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotAccessOtherSellerCompetitorTargets() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/competitor-targets", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(publicCompetitorClient, geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotCreateOtherSellerCompetitorTarget() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/competitor-targets", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seller_card_id":1,"competitor_nm_id":77777,"keyword_label":"coat"}
                                """))
                .andExpect(status().isNotFound());

        verifyNoInteractions(publicCompetitorClient, geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotDeleteOtherSellerCompetitorTarget() throws Exception {
        mockMvc.perform(delete("/api/shops/{shopId}/competitor-targets/{targetId}", sellerBShop.getShopId(), sellerBCompetitorTarget.getId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(publicCompetitorClient, geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotAccessOtherSellerCompetitorInsights() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/competitor-insights", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(publicCompetitorClient, geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotListOtherSellerRecommendations() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/recommendations", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotUpdateOtherSellerRecommendations() throws Exception {
        mockMvc.perform(patch("/api/shops/{shopId}/recommendations/{recommendationId}/acknowledge", sellerBShop.getShopId(), 999L)
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotReadOtherSellerRecommendationDetail() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/recommendations/{recommendationId}", sellerBShop.getShopId(), 999L)
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotAccessOtherSellerDashboardSummary() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/dashboard/summary", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotAccessOtherSellerSkuProblems() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/sku-problems", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sellerCannotAccessOtherSellerSkuProblemSummary() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/sku-problems/summary", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sellerCannotAccessOtherSellerSkuProblemDetail() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/sku-problems/{id}", sellerBShop.getShopId(), sellerBSkuProblem.getId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sellerCannotRecomputeOtherSellerSkuProblems() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/sku-problems/recompute", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sellerCannotAccessOtherSellerSeoOpportunities() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/seo-opportunities", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotAccessOtherSellerAdsIntelligence() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/ads-intelligence", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotAccessOtherSellerSeasonalOpportunities() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/seasonal-opportunities", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotAccessOtherSellerInventoryRisks() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/inventory-risks", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotCreateActionPlanForOtherSellerShop() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/action-plans", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"actionType":"REFRESH_SYNC","targetId":1,"proposedPayload":{"scope":"dashboard"}}
                                """))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotListOtherSellerActionPlans() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/action-plans", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sellerCannotReadOtherSellerActionPlan() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/action-plans/{actionPlanId}", sellerBShop.getShopId(), sellerBActionPlan.getId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sellerCannotApproveOtherSellerActionPlan() throws Exception {
        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", sellerBShop.getShopId(), sellerBActionPlan.getId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotRejectOtherSellerActionPlan() throws Exception {
        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/reject", sellerBShop.getShopId(), sellerBActionPlan.getId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotDismissOtherSellerActionPlan() throws Exception {
        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/dismiss", sellerBShop.getShopId(), sellerBActionPlan.getId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotCompleteOtherSellerActionPlan() throws Exception {
        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/complete", sellerBShop.getShopId(), sellerBActionPlan.getId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService);
    }

    @Test
    void sellerCannotListOtherSellerStrategies() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/strategies", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService, publicCompetitorClient);
    }

    @Test
    void sellerCannotReadOtherSellerStrategy() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/strategies/{strategyId}", sellerBShop.getShopId(), sellerBStrategy.getId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService, publicCompetitorClient);
    }

    @Test
    void sellerCannotGenerateStrategiesForOtherSellerShop() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService, publicCompetitorClient);
    }

    @Test
    void sellerCannotUseCopilotForOtherSellerShop() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/copilot/ask", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"What should I fix today?","limit":3}
                                """))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService, publicCompetitorClient);
    }

    @Test
    void sellerCannotReadOtherSellerMonitoringStatus() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/monitoring-status", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());

        verifyNoInteractions(geminiAiClient, wbApiClient, syncLockService, rateLimiterService, credentialsCryptoService, publicCompetitorClient);
    }

    @Test
    void sellerCannotListOtherSellerActionOutcomes() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/action-outcomes", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sellerCannotReadOtherSellerActionOutcome() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/action-outcomes/{outcomeId}", sellerBShop.getShopId(), sellerBOutcome.getId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sellerCannotListOtherSellerLearningSummary() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/learning-summary", sellerBShop.getShopId())
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void sellerCannotListOtherSellerLearningSummaryByScope() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/learning-summary/{scopeType}", sellerBShop.getShopId(), "ACTION_TYPE")
                        .header("Authorization", "Bearer " + sellerAToken))
                .andExpect(status().isNotFound());
    }

    private WbUserEntity saveUser(String email) {
        return userRepository.save(WbUserEntity.builder()
                .email(email)
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
    }

    private WbActionPlanEntity actionPlan(WbShopEntity shop) {
        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(ActionPlanSourceType.OPERATOR);
        actionPlan.setIntent(ActionPlanIntent.COMMUNICATION_DRAFTING);
        actionPlan.setActionType(ActionType.PREPARE_REPLY_DRAFT);
        actionPlan.setTargetType(ActionTargetType.REVIEW_THREAD);
        actionPlan.setTargetId(null);
        actionPlan.setTitle("Reply draft");
        actionPlan.setReasonSummary("Prepare a reply draft");
        actionPlan.setProposedPayload(java.util.Map.of("threadId", "thread-1"));
        actionPlan.setRiskLevel(ActionPlanRiskLevel.LOW);
        actionPlan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
        actionPlan.setCreatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        actionPlan.setUpdatedAt(java.time.OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        return actionPlan;
    }
}
