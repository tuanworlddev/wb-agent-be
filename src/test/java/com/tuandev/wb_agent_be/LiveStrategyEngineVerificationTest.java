package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorTargetCreateRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAdsIntelligenceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorTargetRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeoOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockSnapshotItemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.AdsIntelligenceService;
import com.tuandev.wb_agent_be.service.AiOrchestratorService;
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.CompetitorIntelligenceService;
import com.tuandev.wb_agent_be.service.SeasonalScoringService;
import com.tuandev.wb_agent_be.service.SeoOpportunityService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.StocksSyncService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_strategy_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_strategy_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_strategy_verification",
        "spring.flyway.schemas=live_strategy_verification",
        "spring.flyway.create-schemas=true",
        "sync.lock-prefix=live-strategy",
        "competitor.request-delay=0ms",
        "competitor.stale-after=6h",
        "competitor.max-targets-per-refresh=1",
        "sync.cards.default-limit=10",
        "sync.cards.default-one-page=true",
        "sync.stocks.default-size-limit=5",
        "sync.stocks.default-warehouse-limit=1",
        "sync.analytics.default-limit=5",
        "sync.analytics.default-period-days=30",
        "sync.analytics.default-one-page=true",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveStrategyEngineVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveStrategyEngineVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_strategy_verification";

    @Autowired
    private DataSource dataSource;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private WbShopRepository shopRepository;
    @Autowired
    private WbShopCredentialsRepository credentialsRepository;
    @Autowired
    private WbCardRepository cardRepository;
    @Autowired
    private WbCardSizeRepository cardSizeRepository;
    @Autowired
    private WbWarehouseRepository warehouseRepository;
    @Autowired
    private WbStockLevelRepository stockLevelRepository;
    @Autowired
    private WbStockSnapshotItemRepository stockSnapshotItemRepository;
    @Autowired
    private WbAnalyticsProductSnapshotRepository analyticsSnapshotRepository;
    @Autowired
    private WbAnalyticsProductHistoryRepository historyRepository;
    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;
    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;
    @Autowired
    private WbRecommendationRepository recommendationRepository;
    @Autowired
    private WbSeoOpportunityRepository seoOpportunityRepository;
    @Autowired
    private WbAdsIntelligenceRepository adsIntelligenceRepository;
    @Autowired
    private WbSeasonalOpportunityRepository seasonalOpportunityRepository;
    @Autowired
    private WbCompetitorTargetRepository competitorTargetRepository;
    @Autowired
    private WbCompetitorSnapshotRepository competitorSnapshotRepository;
    @Autowired
    private WbCompetitorInsightRepository competitorInsightRepository;
    @Autowired
    private WbStrategyRepository strategyRepository;
    @Autowired
    private WbStrategyActionPlanRepository strategyActionPlanRepository;
    @Autowired
    private WbActionPlanRepository actionPlanRepository;
    @Autowired
    private WbSyncStateRepository syncStateRepository;
    @Autowired
    private WbSyncLogRepository syncLogRepository;
    @Autowired
    private ShopService shopService;
    @Autowired
    private CardsSyncService cardsSyncService;
    @Autowired
    private StocksSyncService stocksSyncService;
    @Autowired
    private AnalyticsSyncService analyticsSyncService;
    @Autowired
    private AiOrchestratorService aiOrchestratorService;
    @Autowired
    private SeoOpportunityService seoOpportunityService;
    @Autowired
    private AdsIntelligenceService adsIntelligenceService;
    @Autowired
    private SeasonalScoringService seasonalScoringService;
    @Autowired
    private CompetitorIntelligenceService competitorIntelligenceService;
    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyLiveStrategyGenerationAgainstRealSignals() throws Exception {
        String wbToken = liveWbToken();
        String geminiApiKey = liveGeminiApiKey();
        Assumptions.assumeTrue(wbToken != null && !wbToken.isBlank(), "WB live token is required");
        Assumptions.assumeTrue(geminiApiKey != null && !geminiApiKey.isBlank(), "Gemini API key is required");

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        flyway.clean();
        flyway.migrate();
        clearLocks(1L);

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-strategy-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest request = new ShopRequest();
            request.setName("Live Strategy Shop " + UUID.randomUUID());
            request.setWbApiKey(wbToken);
            shopId = shopService.createShop(user.getUserId(), request).getShopId();
            clearLocks(shopId);

            cardsSyncService.syncCards(user.getUserId(), shopId, 10, true);
            List<WbCardSizeEntity> sizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream().limit(5).toList();
            stocksSyncService.syncStocks(user.getUserId(), shopId, sizes.size(), 1);
            analyticsSyncService.syncAnalytics(user.getUserId(), shopId, 5, 30, true);
            aiOrchestratorService.analyzeShop(user.getUserId(), shopId, aiRequest());

            WbCardEntity firstCard = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream().findFirst().orElseThrow();
            competitorIntelligenceService.upsertTarget(user.getUserId(), shopId, new CompetitorTargetCreateRequest(
                    firstCard.getId(),
                    null,
                    firstCard.getNmId(),
                    "https://www.wildberries.ru/catalog/" + firstCard.getNmId() + "/detail.aspx",
                    firstCard.getTitle(),
                    "live-strategy"
            ));
            String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());
            mockMvc.perform(get("/api/shops/{shopId}/seo-opportunities", shopId)
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/shops/{shopId}/ads-intelligence", shopId)
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/shops/{shopId}/seasonal-opportunities", shopId)
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/shops/{shopId}/competitor-insights", shopId)
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk());

            String generatedJson = mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", shopId)
                            .header("Authorization", "Bearer " + jwt)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            JsonNode generated = objectMapper.readTree(generatedJson);
            String listJson = mockMvc.perform(get("/api/shops/{shopId}/strategies", shopId)
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            JsonNode listed = objectMapper.readTree(listJson);

            List<WbStrategyEntity> strategies = strategyRepository.findAllByShop_ShopIdAndStatusOrderByPriorityScoreDescCreatedAtDesc(shopId, StrategyStatus.ACTIVE);
            assertFalse(strategies.isEmpty(), "Expected persisted strategy rows");
            assertTrue(actionPlanRepository.countByShop_ShopId(shopId) >= strategies.size(), "Expected generated action plans");
            assertTrue(strategyActionPlanRepository.countByStrategy_Shop_ShopId(shopId) >= strategies.size(), "Expected linked action plans");
            assertFalse(generatedJson.contains(wbToken), "Strategy API must not leak WB token");
            assertFalse(generatedJson.contains(geminiApiKey), "Strategy API must not leak Gemini key");

            log.info("LIVE_STRATEGY_REQUEST_SCOPE shopId={} cardsLimit=10 stockSizeLimit=5 warehouseLimit=1 analyticsLimit=5 periodDays=30 aiIntent=INVENTORY_HEALTH aiLimit=5 competitorTargets=1",
                    shopId);
            log.info("LIVE_STRATEGY_DB_STATE cards={} recommendations={} seoRows={} adsRows={} seasonalRows={} competitorInsights={} strategies={} actionPlans={} links={}",
                    cardRepository.countByShop_ShopId(shopId),
                    recommendationRepository.countByShop_ShopId(shopId),
                    seoOpportunityRepository.findAllByShop_ShopId(shopId).size(),
                    adsIntelligenceRepository.findAllByShop_ShopId(shopId).size(),
                    seasonalOpportunityRepository.findAllByShop_ShopId(shopId).size(),
                    competitorInsightRepository.findAllByShop_ShopId(shopId).size(),
                    strategies.size(),
                    actionPlanRepository.countByShop_ShopId(shopId),
                    strategyActionPlanRepository.countByStrategy_Shop_ShopId(shopId));
            log.info("LIVE_STRATEGY_EVIDENCE returned={} persisted={} topType={} topPriority={} topTitle={}",
                    listed.path("items").size(),
                    strategies.size(),
                    strategies.getFirst().getStrategyType(),
                    strategies.getFirst().getPriorityScore(),
                    strategies.getFirst().getTitle());
        } finally {
            if (shopId != null) {
                clearLocks(shopId);
                strategyActionPlanRepository.deleteAll();
                strategyRepository.deleteAll();
                actionPlanRepository.deleteAll();
                competitorInsightRepository.deleteAll();
                competitorSnapshotRepository.deleteAll();
                competitorTargetRepository.deleteAll();
                seasonalOpportunityRepository.deleteAll();
                adsIntelligenceRepository.deleteAll();
                seoOpportunityRepository.deleteAll();
                recommendationRepository.deleteAll();
                aiRecommendationRepository.deleteAll();
                analysisRequestRepository.deleteAll();
                historyRepository.deleteAll();
                analyticsSnapshotRepository.deleteAll();
                stockSnapshotItemRepository.deleteAll();
                stockLevelRepository.deleteAll();
                warehouseRepository.deleteAll();
                cardSizeRepository.deleteAll();
                cardRepository.deleteAll();
                syncLogRepository.deleteAll();
                syncStateRepository.deleteAll();
                credentialsRepository.deleteAll();
                shopRepository.deleteById(shopId);
            }
            userRepository.deleteById(user.getUserId());
            flyway.clean();
        }
    }

    private com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest aiRequest() {
        com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest request = new com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest();
        request.setIntent(com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent.INVENTORY_HEALTH);
        request.setWindowDays(30);
        request.setLimit(5);
        request.setFilters(Map.of());
        return request;
    }

    private String liveWbToken() {
        String explicit = System.getenv("WB_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("WB_API_KEY");
    }

    private String liveGeminiApiKey() {
        String explicit = System.getenv("GEMINI_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("GOOGLE_API_KEY");
    }

    private void clearLocks(Long shopId) {
        redisTemplate.delete("live-strategy:sync:cards:lock:" + shopId).block();
        redisTemplate.delete("live-strategy:sync:stocks:lock:" + shopId).block();
        redisTemplate.delete("live-strategy:sync:analytics:lock:" + shopId).block();
    }
}
