package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.integration.ai.client.GeminiAiClient;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.DecisionLearningService;
import com.tuandev.wb_agent_be.service.DecisionMarketIntelligenceService;
import com.tuandev.wb_agent_be.service.MerchandisingDecisionService;
import com.tuandev.wb_agent_be.service.ResearchAugmentationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RecommendationApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbWarehouseRepository warehouseRepository;

    @Autowired
    private WbStockLevelRepository stockLevelRepository;

    @Autowired
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Autowired
    private WbAnalyticsProductHistoryRepository historyRepository;

    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;

    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;

    @Autowired
    private WbRecommendationRepository recommendationRepository;

    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    private GeminiAiClient geminiAiClient;

    @MockitoBean
    private DecisionLearningService decisionLearningService;

    @MockitoBean
    private DecisionMarketIntelligenceService decisionMarketIntelligenceService;

    @MockitoBean
    private ResearchAugmentationService researchAugmentationService;

    @MockitoBean
    private MerchandisingDecisionService merchandisingDecisionService;

    private String jwt;
    private Long shopId;

    @BeforeEach
    void setUp() {
        recommendationRepository.deleteAll();
        aiRecommendationRepository.deleteAll();
        analysisRequestRepository.deleteAll();
        stockLevelRepository.deleteAll();
        historyRepository.deleteAll();
        snapshotRepository.deleteAll();
        warehouseRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("recommendations-owner@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Recommendation Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(2002L);
        card.setImtId(6002L);
        card.setTitle("Zero Stock Coat");
        card.setBrand("Winter Line");
        card.setSubjectName("Coat");
        card.setIsActive(true);

        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setChrtId(9002L);
        size.setTechSize("L");
        size.setWbSize("48");
        card.addSize(size);
        card = cardRepository.save(card);
        WbCardSizeEntity savedSize = card.getSizes().getFirst();

        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setWbWarehouseId(103L);
        warehouse.setName("Primary");
        warehouse.setIsActive(true);
        warehouse.setSyncedAt(OffsetDateTime.now());
        warehouse = warehouseRepository.save(warehouse);

        WbStockLevelEntity stock = new WbStockLevelEntity();
        stock.setShop(shop);
        stock.setWarehouse(warehouse);
        stock.setCard(card);
        stock.setCardSize(savedSize);
        stock.setChrtId(savedSize.getChrtId());
        stock.setAmount(0);
        stock.setSyncedAt(OffsetDateTime.now());
        stockLevelRepository.save(stock);

        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        snapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        snapshot.setSelectedOpenCount(70L);
        snapshot.setSelectedCartCount(14L);
        snapshot.setSelectedOrderCount(6L);
        snapshot.setSelectedOrderSum(9000L);
        snapshot.setSelectedCartToOrderPercent(15);
        snapshot.setCurrency("RUB");
        snapshot.setSyncedAt(OffsetDateTime.now());
        snapshotRepository.save(snapshot);

        historyRepository.save(history(shop, card, LocalDate.of(2026, 3, 27), 2L, 18L));

        when(geminiAiClient.generateStructuredAnalysis(anyString())).thenReturn("""
                {
                  "summary": "Inventory health is critical for the zero-stock coat.",
                  "key_findings": ["The coat is out of stock", "Demand still exists"],
                  "reasons": ["No units are available", "Recent opens indicate ongoing interest"],
                  "suggested_actions": ["Restock immediately", "Pause promotion until stock recovers"],
                  "risk_level": "HIGH"
                }
                """);
        when(geminiAiClient.modelName()).thenReturn("gemini-mock");
        when(decisionLearningService.recommendationProfile(shopId, AiAnalysisIntent.INVENTORY_HEALTH))
                .thenReturn(new DecisionLearningService.DecisionLearningProfile(
                        1,
                        2,
                        1,
                        "ack_recommendation success=80% negative=0% across 5 conclusive outcomes; historically effective.",
                        List.of("ACK_RECOMMENDATION")
                ));
        when(decisionMarketIntelligenceService.recommendationProfile(shopId, AiAnalysisIntent.INVENTORY_HEALTH))
                .thenReturn(new DecisionMarketIntelligenceService.DecisionMarketProfile(
                        0,
                        1,
                        2,
                        "1 competitor signal shows stronger listing proof.",
                        "shop-level analytics history is rising from opens=18/orders=2 to opens=30/orders=4.",
                        List.of("stronger_competitors", "analytics_history_rising")
                ));
        when(researchAugmentationService.retrieveForPath(org.mockito.ArgumentMatchers.any(), anyString()))
                .thenReturn(new ResearchAugmentationService.ResearchAugmentationBundle(
                        ResearchAugmentationService.ResearchRuntimePath.RECOMMENDATION_GENERATION.name(),
                        "inventory health merchandising",
                        List.of(),
                        List.of(),
                        null
                ));
        when(merchandisingDecisionService.recommendationProfile(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new MerchandisingDecisionService.MerchandisingDecisionProfile(
                        1,
                        com.tuandev.wb_agent_be.domain.entity.MerchandisingRiskLevel.HIGH,
                        "Inventory health: current trend data supports earlier merchandising attention.",
                        com.tuandev.wb_agent_be.domain.entity.ActionType.PREPARE_LISTING_UPDATE,
                        "Sequence merchandising fixes before new growth actions.",
                        "Competitor pressure mattered; market trend mattered; signal groups used: strategy_signals, competitor, market_trend.",
                        3,
                        List.of("strategy_signals", "competitor", "market_trend"),
                        true,
                        true,
                        false,
                        false
                ));
    }

    @Test
    void listRecommendations_filtersByStatusPriorityIntentDateAndPagination() throws Exception {
        AiAnalyzeRequest request = new AiAnalyzeRequest();
        request.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        request.setWindowDays(7);
        request.setLimit(5);
        request.setFilters(Map.of());

        mockMvc.perform(post("/api/shops/{shopId}/ai/analyze", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/shops/{shopId}/recommendations", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("status", RecommendationStatus.OPEN.name())
                        .param("priority", RecommendationPriority.CRITICAL.name())
                        .param("intent", AiAnalysisIntent.INVENTORY_HEALTH.name())
                        .param("createdFrom", LocalDate.now().minusDays(1).toString())
                        .param("createdTo", LocalDate.now().plusDays(1).toString())
                        .param("page", "0")
                        .param("size", "1")
                        .param("sort", "PRIORITY_DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.page", is(0)))
                .andExpect(jsonPath("$.size", is(1)))
                .andExpect(jsonPath("$.total_elements", is(2)))
                .andExpect(jsonPath("$.total_pages", is(2)))
                .andExpect(jsonPath("$.sort", is("PRIORITY_DESC")))
                .andExpect(jsonPath("$.items[0].status", is("OPEN")))
                .andExpect(jsonPath("$.items[0].priority", is("CRITICAL")))
                .andExpect(jsonPath("$.items[0].intent", is("INVENTORY_HEALTH")))
                .andExpect(jsonPath("$.items[0].suggested_action").exists())
                .andExpect(jsonPath("$.items[0].learning_influence_summary").exists())
                .andExpect(jsonPath("$.items[0].learning_signal_count", is(1)))
                .andExpect(jsonPath("$.items[0].learning_confidence_adjustment", is(2)))
                .andExpect(jsonPath("$.items[0].competitor_influence_summary").exists())
                .andExpect(jsonPath("$.items[0].competitor_signal_strength", is(1)))
                .andExpect(jsonPath("$.items[0].market_trend_summary").exists())
                .andExpect(jsonPath("$.items[0].market_trend_signal_strength", is(2)))
                .andExpect(jsonPath("$.items[0].merchandising_details.merchandisingRiskLevel", is("HIGH")))
                .andExpect(jsonPath("$.items[0].merchandising_details.merchandisingRecommendedNextActionType", is("PREPARE_LISTING_UPDATE")))
                .andExpect(jsonPath("$.items[0].analysis_id").exists())
                .andExpect(jsonPath("$.items[0].ai_recommendation_id").exists())
                .andExpect(jsonPath("$.items[0].updated_at").exists());
    }

    @Test
    void repeatedAnalysis_reusesExistingOpenRecommendations() throws Exception {
        AiAnalyzeRequest request = new AiAnalyzeRequest();
        request.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        request.setWindowDays(7);
        request.setLimit(5);
        request.setFilters(Map.of());

        mockMvc.perform(post("/api/shops/{shopId}/ai/analyze", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        List<WbRecommendationEntity> firstRunRecommendations = recommendationRepository.findAll().stream()
                .sorted(Comparator.comparing(WbRecommendationEntity::getId))
                .toList();
        List<Long> firstRunIds = firstRunRecommendations.stream().map(WbRecommendationEntity::getId).toList();
        List<OffsetDateTime> firstRunUpdatedAt = firstRunRecommendations.stream().map(WbRecommendationEntity::getUpdatedAt).toList();
        assertEquals(2, firstRunRecommendations.size());

        mockMvc.perform(post("/api/shops/{shopId}/ai/analyze", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        List<WbRecommendationEntity> secondRunRecommendations = recommendationRepository.findAll().stream()
                .sorted(Comparator.comparing(WbRecommendationEntity::getId))
                .toList();

        assertEquals(2, secondRunRecommendations.size());
        assertEquals(firstRunIds, secondRunRecommendations.stream().map(WbRecommendationEntity::getId).toList());
        assertEquals(RecommendationStatus.OPEN, secondRunRecommendations.getFirst().getStatus());
        assertNotEquals(firstRunUpdatedAt.getFirst(), secondRunRecommendations.getFirst().getUpdatedAt());
    }

    @Test
    void statusEndpoints_enforceLifecycleTransitions() throws Exception {
        AiAnalyzeRequest request = new AiAnalyzeRequest();
        request.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        request.setWindowDays(7);
        request.setLimit(5);
        request.setFilters(Map.of());

        mockMvc.perform(post("/api/shops/{shopId}/ai/analyze", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        Long recommendationId = recommendationRepository.findAll().stream()
                .map(WbRecommendationEntity::getId)
                .min(Long::compareTo)
                .orElseThrow();

        mockMvc.perform(patch("/api/shops/{shopId}/recommendations/{recommendationId}/acknowledge", shopId, recommendationId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACKNOWLEDGED")))
                .andExpect(jsonPath("$.resolved_at").isEmpty());

        mockMvc.perform(patch("/api/shops/{shopId}/recommendations/{recommendationId}/complete", shopId, recommendationId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("COMPLETED")))
                .andExpect(jsonPath("$.resolved_at").exists());

        mockMvc.perform(patch("/api/shops/{shopId}/recommendations/{recommendationId}/dismiss", shopId, recommendationId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isConflict());
    }

    private WbAnalyticsProductHistoryEntity history(WbShopEntity shop, WbCardEntity card, LocalDate date, long orders, long opens) {
        WbAnalyticsProductHistoryEntity history = new WbAnalyticsProductHistoryEntity();
        history.setShop(shop);
        history.setCard(card);
        history.setNmId(card.getNmId());
        history.setTitle(card.getTitle());
        history.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        history.setBucketDate(date);
        history.setOrderCount(orders);
        history.setOpenCount(opens);
        history.setOrderSum(orders * 1000);
        history.setCartToOrderConversion(20);
        history.setAddToCartConversion(30);
        history.setSyncedAt(OffsetDateTime.now());
        return history;
    }
}
