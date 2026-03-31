package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorTargetEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorTargetRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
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
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.CompetitorIntelligenceService;
import com.tuandev.wb_agent_be.service.RecommendationService;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_competitor_market_intelligence_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_competitor_market_intelligence_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_competitor_market_intelligence_verification",
        "spring.flyway.schemas=live_competitor_market_intelligence_verification",
        "spring.flyway.create-schemas=true",
        "sync.lock-prefix=live-competitor-market",
        "workflows.temporal.enabled=false",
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
class LiveCompetitorMarketIntelligenceVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveCompetitorMarketIntelligenceVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_competitor_market_intelligence_verification";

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
    private WbAnalyticsProductHistoryRepository historyRepository;
    @Autowired
    private WbCompetitorTargetRepository competitorTargetRepository;
    @Autowired
    private WbCompetitorSnapshotRepository competitorSnapshotRepository;
    @Autowired
    private WbCompetitorInsightRepository competitorInsightRepository;
    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;
    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;
    @Autowired
    private WbRecommendationRepository recommendationRepository;
    @Autowired
    private WbStrategyRepository strategyRepository;
    @Autowired
    private WbStrategyActionPlanRepository strategyActionPlanRepository;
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
    private CompetitorIntelligenceService competitorIntelligenceService;
    @Autowired
    private RecommendationService recommendationService;
    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyCompetitorAndMarketSignalsInfluenceStrategyAndRecommendations() throws Exception {
        String wbToken = liveWbToken();
        Assumptions.assumeTrue(wbToken != null && !wbToken.isBlank(), "WB live token is required");

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        flyway.clean();
        flyway.migrate();

        Long shopId = null;
        try {
            WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                    .email("live-competitor-market-" + UUID.randomUUID() + "@test.com")
                    .passwordHash("hash")
                    .role(UserRole.ROLE_SELLER)
                    .status(UserStatus.ACTIVE)
                    .build());
            String sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());

            ShopRequest request = new ShopRequest();
            request.setName("Live Competitor Market Shop " + UUID.randomUUID());
            request.setWbApiKey(wbToken);
            shopId = shopService.createShop(seller.getUserId(), request).getShopId();
            clearLocks(shopId);

            cardsSyncService.syncCards(seller.getUserId(), shopId, 10, true);
            List<WbCardSizeEntity> sizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream()
                    .limit(5)
                    .toList();
            assertFalse(sizes.isEmpty(), "Expected synced sizes before competitor/market verification");
            stocksSyncService.syncStocks(seller.getUserId(), shopId, sizes.size(), 1);
            analyticsSyncService.syncAnalytics(seller.getUserId(), shopId, 5, 30, true);

            WbCardEntity firstCard = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream()
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Expected at least one seller card"));

            forceLowStock(firstCard.getId(), shopId);
            seedCompetitorSnapshot(firstCard, shopId);
            seedRisingHistory(shopRepository.findById(shopId).orElseThrow(), firstCard);
            ReflectionTestUtils.invokeMethod(
                    competitorIntelligenceService,
                    "rebuildInsightsFromPersistedSnapshots",
                    shopRepository.findById(shopId).orElseThrow()
            );

            WbShopEntity shop = shopRepository.findById(shopId).orElseThrow();
            createRecommendation(shop, firstCard);

            String strategyJson = mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", shopId)
                            .header("Authorization", "Bearer " + sellerJwt)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            String recommendationJson = mockMvc.perform(get("/api/shops/{shopId}/recommendations", shopId)
                            .header("Authorization", "Bearer " + sellerJwt)
                            .param("page", "0")
                            .param("size", "10"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            JsonNode strategy = objectMapper.readTree(strategyJson).path("items").get(0);
            JsonNode recommendation = objectMapper.readTree(recommendationJson).path("items").get(0);

            assertTrue(competitorInsightRepository.count() > 0, "Expected persisted competitor insights");
            assertTrue(strategy.path("supporting_signals").has("competitorInfluenceSummary"));
            assertTrue(strategy.path("supporting_signals").has("marketTrendSummary"));
            assertTrue(strategy.path("supporting_signals").path("competitorSignalStrength").asInt() > 0);
            assertTrue(strategy.path("supporting_signals").path("marketTrendSignalStrength").asInt() > 0);

            assertTrue(recommendation.path("competitor_influence_summary").isTextual());
            assertTrue(recommendation.path("market_trend_summary").isTextual());
            assertTrue(recommendation.path("competitor_signal_strength").asInt() > 0);
            assertTrue(recommendation.path("market_trend_signal_strength").asInt() > 0);

            WbRecommendationEntity persistedRecommendation = recommendationRepository.findByShop_ShopId(shopId).stream()
                    .findFirst()
                    .orElseThrow();
            assertTrue(persistedRecommendation.getCompetitorSignalStrength() > 0);
            assertTrue(persistedRecommendation.getMarketTrendSignalStrength() > 0);

            log.info(
                    "LIVE_COMPETITOR_MARKET_EVIDENCE shopId={} competitorInsights={} strategyCompetitorStrength={} strategyMarketStrength={} recommendationCompetitorStrength={} recommendationMarketStrength={}",
                    shopId,
                    competitorInsightRepository.count(),
                    strategy.path("supporting_signals").path("competitorSignalStrength").asInt(),
                    strategy.path("supporting_signals").path("marketTrendSignalStrength").asInt(),
                    recommendation.path("competitor_signal_strength").asInt(),
                    recommendation.path("market_trend_signal_strength").asInt()
            );
        } finally {
            if (shopId != null) {
                clearLocks(shopId);
            }
            strategyActionPlanRepository.deleteAll();
            strategyRepository.deleteAll();
            recommendationRepository.deleteAll();
            aiRecommendationRepository.deleteAll();
            analysisRequestRepository.deleteAll();
            competitorInsightRepository.deleteAll();
            competitorSnapshotRepository.deleteAll();
            competitorTargetRepository.deleteAll();
            historyRepository.deleteAll();
            stockSnapshotItemRepository.deleteAll();
            stockLevelRepository.deleteAll();
            warehouseRepository.deleteAll();
            cardSizeRepository.deleteAll();
            cardRepository.deleteAll();
            credentialsRepository.deleteAll();
            syncLogRepository.deleteAll();
            syncStateRepository.deleteAll();
            shopRepository.deleteAll();
            userRepository.deleteAll();
        }
    }

    private void createRecommendation(WbShopEntity shop, WbCardEntity card) {
        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
        analysisRequest.setContextJson(Map.of("focusNmIds", List.of(card.getNmId())));
        analysisRequest.setRequestedAt(OffsetDateTime.now().minusMinutes(5));
        analysisRequest.setCompletedAt(OffsetDateTime.now().minusMinutes(4));
        analysisRequest = analysisRequestRepository.save(analysisRequest);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setShop(shop);
        aiRecommendation.setAnalysisRequest(analysisRequest);
        aiRecommendation.setModelName("live-competitor-market-proof");
        aiRecommendation.setSummary("Inventory pressure matters more while demand and competitor pressure are rising.");
        aiRecommendation.setKeyFindings(List.of("Core product is under stock pressure"));
        aiRecommendation.setReasons(List.of("Demand and competitor pressure remain observable in persisted data"));
        aiRecommendation.setSuggestedActions(List.of("Restock and stabilize listing competitiveness"));
        aiRecommendation.setRiskLevel(AiRiskLevel.HIGH);
        aiRecommendation.setRawResponse(Map.of("proof", true));
        aiRecommendation.setGeneratedAt(OffsetDateTime.now().minusMinutes(3));
        aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

        recommendationService.createRecommendations(shop, analysisRequest, aiRecommendation);
    }

    private void forceLowStock(Long cardId, Long shopId) {
        List<WbStockLevelEntity> stockLevels = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId).stream()
                .filter(level -> level.getCard() != null && cardId.equals(level.getCard().getId()))
                .toList();
        stockLevels.forEach(level -> level.setAmount(0));
        stockLevelRepository.saveAll(stockLevels);
    }

    private void seedCompetitorSnapshot(WbCardEntity sellerCard, Long shopId) {
        WbCompetitorTargetEntity target = new WbCompetitorTargetEntity();
        target.setShop(shopRepository.findById(shopId).orElseThrow());
        target.setSellerCard(sellerCard);
        target.setSellerNmId(sellerCard.getNmId());
        target.setCompetitorNmId(sellerCard.getNmId() + 1000);
        target.setCompetitorUrl("https://www.wildberries.ru/catalog/%d/detail.aspx".formatted(sellerCard.getNmId() + 1000));
        target.setIsActive(true);
        target.setCreatedAt(OffsetDateTime.now().minusMinutes(2));
        target.setUpdatedAt(OffsetDateTime.now().minusMinutes(2));
        target = competitorTargetRepository.save(target);

        WbCompetitorSnapshotEntity snapshot = new WbCompetitorSnapshotEntity();
        snapshot.setShop(target.getShop());
        snapshot.setSellerCard(sellerCard);
        snapshot.setSellerNmId(sellerCard.getNmId());
        snapshot.setCompetitorTarget(target);
        snapshot.setCompetitorNmId(target.getCompetitorNmId());
        snapshot.setTitle(sellerCard.getTitle() + " Competitor");
        snapshot.setPrice(BigDecimal.valueOf(799));
        snapshot.setRating(BigDecimal.valueOf(4.9));
        snapshot.setReviewCount(220);
        snapshot.setImageCount(9);
        snapshot.setAttributeRichness(14);
        snapshot.setObservedAt(OffsetDateTime.now().minusMinutes(1));
        snapshot.setCreatedAt(OffsetDateTime.now().minusMinutes(1));
        snapshot.setUpdatedAt(OffsetDateTime.now().minusMinutes(1));
        snapshot.setRawPayload(Map.of("proof", "seeded"));
        competitorSnapshotRepository.save(snapshot);
    }

    private void seedRisingHistory(WbShopEntity shop, WbCardEntity card) {
        historyRepository.save(history(shop, card, LocalDate.now().minusDays(7), 12L, 1L));
        historyRepository.save(history(shop, card, LocalDate.now().minusDays(1), 46L, 4L));
    }

    private WbAnalyticsProductHistoryEntity history(WbShopEntity shop, WbCardEntity card, LocalDate date, long opens, long orders) {
        WbAnalyticsProductHistoryEntity row = new WbAnalyticsProductHistoryEntity();
        row.setShop(shop);
        row.setCard(card);
        row.setNmId(card.getNmId());
        row.setTitle(card.getTitle());
        row.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        row.setBucketDate(date);
        row.setOpenCount(opens);
        row.setOrderCount(orders);
        row.setSyncedAt(OffsetDateTime.now().minusMinutes(1));
        return row;
    }

    private void clearLocks(Long shopId) {
        redisTemplate.delete("live-competitor-market:sync:cards:lock:" + shopId).block();
        redisTemplate.delete("live-competitor-market:sync:stocks:lock:" + shopId).block();
        redisTemplate.delete("live-competitor-market:sync:analytics:lock:" + shopId).block();
    }

    private String liveWbToken() {
        String direct = System.getenv("LIVE_WB_API_KEY");
        if (direct != null && !direct.isBlank()) {
            return direct.trim();
        }
        String fallback = System.getenv("WB_API_KEY");
        return fallback == null || fallback.isBlank() ? null : fallback.trim();
    }
}
