package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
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
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSkuProblemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DashboardSummaryApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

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
    private WbSkuProblemRepository skuProblemRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private JwtUtils jwtUtils;

    private String jwt;
    private Long shopId;
    private WbShopEntity shop;
    private WbAiAnalysisRequestEntity analysisRequest;
    private WbAiRecommendationEntity aiRecommendation;

    @BeforeEach
    void setUp() {
        recommendationRepository.deleteAll();
        skuProblemRepository.deleteAll();
        aiRecommendationRepository.deleteAll();
        analysisRequestRepository.deleteAll();
        syncLogRepository.deleteAll();
        syncStateRepository.deleteAll();
        stockLevelRepository.deleteAll();
        historyRepository.deleteAll();
        snapshotRepository.deleteAll();
        warehouseRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("dashboard@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Dashboard Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
        analysisRequest.setContextJson(Map.of("products", List.of()));
        analysisRequest.setRequestedAt(OffsetDateTime.parse("2026-03-29T08:00:00Z"));
        analysisRequest.setCompletedAt(OffsetDateTime.parse("2026-03-29T08:01:00Z"));
        analysisRequest = analysisRequestRepository.save(analysisRequest);

        aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setAnalysisRequest(analysisRequest);
        aiRecommendation.setShop(shop);
        aiRecommendation.setModelName("gemini-mock");
        aiRecommendation.setSummary("summary");
        aiRecommendation.setKeyFindings(List.of("finding"));
        aiRecommendation.setReasons(List.of("reason"));
        aiRecommendation.setSuggestedActions(List.of("action"));
        aiRecommendation.setRiskLevel(AiRiskLevel.HIGH);
        aiRecommendation.setRawResponse(Map.of("summary", "summary"));
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-29T08:02:00Z"));
        aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

        seedCatalogAndInventory();
        seedAnalytics();
        seedRecommendations();
        seedSkuProblems();
        seedSyncState();
    }

    @Test
    void dashboardSummary_returnsAggregatedShopScopedOverview() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/dashboard/summary", shopId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shop.shopId", is(shopId.intValue())))
                .andExpect(jsonPath("$.shop.shopName", is("Dashboard Shop")))
                .andExpect(jsonPath("$.products.totalCards", is(2)))
                .andExpect(jsonPath("$.products.activeCards", is(1)))
                .andExpect(jsonPath("$.products.inactiveCards", is(1)))
                .andExpect(jsonPath("$.inventory.totalTrackedSizes", is(3)))
                .andExpect(jsonPath("$.inventory.totalUnits", is(13)))
                .andExpect(jsonPath("$.inventory.zeroStockCount", is(1)))
                .andExpect(jsonPath("$.inventory.lowStockCount", is(1)))
                .andExpect(jsonPath("$.inventory.lowStockThresholdUsed", is(5)))
                .andExpect(jsonPath("$.analytics.snapshotProductCount", is(2)))
                .andExpect(jsonPath("$.analytics.historyProductCount", is(2)))
                .andExpect(jsonPath("$.analytics.latestWindowStart", is("2026-03-01")))
                .andExpect(jsonPath("$.analytics.latestWindowEnd", is("2026-03-28")))
                .andExpect(jsonPath("$.analytics.latestCurrency", is("RUB")))
                .andExpect(jsonPath("$.recommendations.openTotal", is(4)))
                .andExpect(jsonPath("$.recommendations.openByPriority.CRITICAL", is(1)))
                .andExpect(jsonPath("$.recommendations.openByPriority.HIGH", is(2)))
                .andExpect(jsonPath("$.recommendations.openByPriority.MEDIUM", is(0)))
                .andExpect(jsonPath("$.recommendations.openByPriority.LOW", is(1)))
                .andExpect(jsonPath("$.recommendations.openByIntent.INVENTORY_HEALTH", is(2)))
                .andExpect(jsonPath("$.recommendations.openByIntent.AD_CANDIDATES", is(1)))
                .andExpect(jsonPath("$.recommendations.openByIntent.SEASONAL_OPPORTUNITIES", is(1)))
                .andExpect(jsonPath("$.recommendations.openByIntent.SLOW_MOVERS", is(0)))
                .andExpect(jsonPath("$.problem_pressure.openTotal", is(3)))
                .andExpect(jsonPath("$.problem_pressure.criticalCount", is(1)))
                .andExpect(jsonPath("$.problem_pressure.highCount", is(1)))
                .andExpect(jsonPath("$.problem_pressure.lowConversionCount", is(1)))
                .andExpect(jsonPath("$.problem_pressure.stockRiskCount", is(1)))
                .andExpect(jsonPath("$.sync_status.cards.status", is("COMPLETED")))
                .andExpect(jsonPath("$.sync_status.cards.lastSuccessfulSyncAt", is("2026-03-29T07:00Z")))
                .andExpect(jsonPath("$.sync_status.cards.lastAttemptAt", is("2026-03-29T07:05Z")))
                .andExpect(jsonPath("$.sync_status.inventory.status", is("FAILED")))
                .andExpect(jsonPath("$.sync_status.inventory.lastSuccessfulSyncAt", is("2026-03-28T06:00Z")))
                .andExpect(jsonPath("$.sync_status.inventory.lastAttemptAt", is("2026-03-29T06:30Z")))
                .andExpect(jsonPath("$.sync_status.analytics.status", is("COMPLETED")))
                .andExpect(jsonPath("$.sync_status.analytics.lastSuccessfulSyncAt", is("2026-03-29T05:00Z")))
                .andExpect(jsonPath("$.sync_status.analytics.lastAttemptAt", is("2026-03-29T05:15Z")))
                .andExpect(jsonPath("$.highlights.length()", is(4)))
                .andExpect(jsonPath("$.top_critical_sku_problems.length()", is(1)))
                .andExpect(jsonPath("$.top_critical_sku_problems[0].product_title", is("Active Coat")))
                .andExpect(jsonPath("$.top_critical_sku_problems[0].problem_type", is("OUT_OF_STOCK_RISK")))
                .andExpect(jsonPath("$.highlights[0].title", is("Critical restock immediately")))
                .andExpect(jsonPath("$.highlights[1].title", is("High priority newer")))
                .andExpect(jsonPath("$.highlights[2].title", is("High priority older")))
                .andExpect(jsonPath("$.highlights[3].title", is("Low priority housekeeping")));
    }

    private void seedSkuProblems() {
        WbCardEntity activeCard = cardRepository.findByShop_ShopIdAndNmId(shopId, 2001L).orElseThrow();
        WbCardEntity inactiveCard = cardRepository.findByShop_ShopIdAndNmId(shopId, 2002L).orElseThrow();

        skuProblemRepository.save(problem(activeCard, SkuProblemType.OUT_OF_STOCK_RISK, SkuProblemSeverity.CRITICAL, 94, "REFRESH_SYNC"));
        skuProblemRepository.save(problem(activeCard, SkuProblemType.LOW_CONVERSION, SkuProblemSeverity.HIGH, 72, "RUN_AI_ANALYSIS"));
        skuProblemRepository.save(problem(inactiveCard, SkuProblemType.SEO_WEAK, SkuProblemSeverity.MEDIUM, 58, "PREPARE_LISTING_UPDATE"));
    }

    private WbSkuProblemEntity problem(WbCardEntity card,
                                       SkuProblemType type,
                                       SkuProblemSeverity severity,
                                       int score,
                                       String suggestedAction) {
        WbSkuProblemEntity problem = new WbSkuProblemEntity();
        problem.setShop(shop);
        problem.setCard(card);
        problem.setNmId(card.getNmId());
        problem.setProblemType(type);
        problem.setSeverity(severity);
        problem.setScore(score);
        problem.setTitle(type.name());
        problem.setSummary("Problem summary");
        problem.setReason("Problem reason");
        problem.setSuggestedAction(suggestedAction);
        problem.setSignals(Map.of("source", "dashboard-test"));
        problem.setStatus(SkuProblemStatus.OPEN);
        problem.setFirstDetectedAt(OffsetDateTime.parse("2026-03-29T10:00:00Z"));
        problem.setLastDetectedAt(OffsetDateTime.parse("2026-03-29T10:00:00Z"));
        problem.setCreatedAt(OffsetDateTime.parse("2026-03-29T10:00:00Z"));
        problem.setUpdatedAt(OffsetDateTime.parse("2026-03-29T10:00:00Z"));
        return problem;
    }

    private void seedCatalogAndInventory() {
        WbCardEntity activeCard = new WbCardEntity();
        activeCard.setShop(shop);
        activeCard.setNmId(2001L);
        activeCard.setImtId(5001L);
        activeCard.setTitle("Active Coat");
        activeCard.setBrand("North");
        activeCard.setSubjectName("Coat");
        activeCard.setIsActive(true);
        activeCard.addSize(size(9001L, "S", "44"));
        activeCard.addSize(size(9002L, "M", "46"));
        activeCard = cardRepository.save(activeCard);

        WbCardEntity inactiveCard = new WbCardEntity();
        inactiveCard.setShop(shop);
        inactiveCard.setNmId(2002L);
        inactiveCard.setImtId(5002L);
        inactiveCard.setTitle("Inactive Coat");
        inactiveCard.setBrand("North");
        inactiveCard.setSubjectName("Coat");
        inactiveCard.setIsActive(false);
        inactiveCard.addSize(size(9003L, "L", "48"));
        inactiveCard = cardRepository.save(inactiveCard);

        WbCardSizeEntity size1 = activeCard.getSizes().get(0);
        WbCardSizeEntity size2 = activeCard.getSizes().get(1);
        WbCardSizeEntity size3 = inactiveCard.getSizes().getFirst();

        WbWarehouseEntity warehouseA = warehouse("Warehouse A", 301L);
        WbWarehouseEntity warehouseB = warehouse("Warehouse B", 302L);

        stockLevelRepository.save(stock(activeCard, size1, warehouseA, 0));
        stockLevelRepository.save(stock(activeCard, size1, warehouseB, 0));
        stockLevelRepository.save(stock(activeCard, size2, warehouseA, 1));
        stockLevelRepository.save(stock(activeCard, size2, warehouseB, 2));
        stockLevelRepository.save(stock(inactiveCard, size3, warehouseA, 10));
    }

    private void seedAnalytics() {
        WbCardEntity activeCard = cardRepository.findByShop_ShopIdAndNmId(shopId, 2001L).orElseThrow();
        WbCardEntity inactiveCard = cardRepository.findByShop_ShopIdAndNmId(shopId, 2002L).orElseThrow();

        snapshotRepository.save(snapshot(activeCard, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), "RUB"));
        snapshotRepository.save(snapshot(activeCard, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 28), "RUB"));
        snapshotRepository.save(snapshot(inactiveCard, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 28), "RUB"));

        historyRepository.save(history(activeCard, LocalDate.of(2026, 3, 20)));
        historyRepository.save(history(inactiveCard, LocalDate.of(2026, 3, 21)));
        historyRepository.save(history(inactiveCard, LocalDate.of(2026, 2, 10)));
    }

    private void seedRecommendations() {
        saveRecommendation("Critical restock immediately", RecommendationPriority.CRITICAL, RecommendationStatus.OPEN, AiAnalysisIntent.INVENTORY_HEALTH, OffsetDateTime.parse("2026-03-29T08:00:00Z"));
        saveRecommendation("High priority older", RecommendationPriority.HIGH, RecommendationStatus.OPEN, AiAnalysisIntent.AD_CANDIDATES, OffsetDateTime.parse("2026-03-29T07:00:00Z"));
        saveRecommendation("High priority newer", RecommendationPriority.HIGH, RecommendationStatus.OPEN, AiAnalysisIntent.INVENTORY_HEALTH, OffsetDateTime.parse("2026-03-29T09:00:00Z"));
        saveRecommendation("Low priority housekeeping", RecommendationPriority.LOW, RecommendationStatus.OPEN, AiAnalysisIntent.SEASONAL_OPPORTUNITIES, OffsetDateTime.parse("2026-03-29T06:00:00Z"));
        saveRecommendation("Acknowledged item", RecommendationPriority.MEDIUM, RecommendationStatus.ACKNOWLEDGED, AiAnalysisIntent.SLOW_MOVERS, OffsetDateTime.parse("2026-03-29T05:00:00Z"));
    }

    private void seedSyncState() {
        WbSyncStateEntity cards = new WbSyncStateEntity();
        cards.setShopId(shopId);
        cards.setSyncName("cards");
        cards.setStatus(SyncStatus.COMPLETED);
        cards.setLastSuccessfulSyncAt(OffsetDateTime.parse("2026-03-29T07:00:00Z"));
        cards.setLastAttemptAt(OffsetDateTime.parse("2026-03-29T07:05:00Z"));
        cards.setNextScheduledAt(OffsetDateTime.parse("2026-03-29T07:35:00Z"));
        cards.setStaleAfterAt(OffsetDateTime.parse("2026-03-29T07:30:00Z"));
        syncStateRepository.save(cards);

        WbSyncStateEntity stocks = new WbSyncStateEntity();
        stocks.setShopId(shopId);
        stocks.setSyncName("stocks");
        stocks.setStatus(SyncStatus.FAILED);
        stocks.setLastSuccessfulSyncAt(OffsetDateTime.parse("2026-03-28T06:00:00Z"));
        stocks.setLastAttemptAt(OffsetDateTime.parse("2026-03-29T06:30:00Z"));
        stocks.setFailureCount(1);
        syncStateRepository.save(stocks);

        WbSyncStateEntity analytics = new WbSyncStateEntity();
        analytics.setShopId(shopId);
        analytics.setSyncName("analytics");
        analytics.setStatus(SyncStatus.COMPLETED);
        analytics.setLastSuccessfulSyncAt(OffsetDateTime.parse("2026-03-29T05:00:00Z"));
        analytics.setLastAttemptAt(OffsetDateTime.parse("2026-03-29T05:15:00Z"));
        analytics.setNextScheduledAt(OffsetDateTime.parse("2026-03-29T06:30:00Z"));
        analytics.setStaleAfterAt(OffsetDateTime.parse("2026-03-29T06:30:00Z"));
        syncStateRepository.save(analytics);

        syncLogRepository.save(syncLog("cards", OffsetDateTime.parse("2026-03-29T07:05:00Z"), SyncStatus.COMPLETED));
        syncLogRepository.save(syncLog("stocks", OffsetDateTime.parse("2026-03-29T06:30:00Z"), SyncStatus.FAILED));
        syncLogRepository.save(syncLog("analytics", OffsetDateTime.parse("2026-03-29T05:15:00Z"), SyncStatus.COMPLETED));
    }

    private WbCardSizeEntity size(long chrtId, String techSize, String wbSize) {
        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setChrtId(chrtId);
        size.setTechSize(techSize);
        size.setWbSize(wbSize);
        return size;
    }

    private WbWarehouseEntity warehouse(String name, long wbWarehouseId) {
        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setName(name);
        warehouse.setWbWarehouseId(wbWarehouseId);
        warehouse.setIsActive(true);
        warehouse.setSyncedAt(OffsetDateTime.now());
        return warehouseRepository.save(warehouse);
    }

    private WbStockLevelEntity stock(WbCardEntity card, WbCardSizeEntity size, WbWarehouseEntity warehouse, int amount) {
        WbStockLevelEntity stock = new WbStockLevelEntity();
        stock.setShop(shop);
        stock.setWarehouse(warehouse);
        stock.setCard(card);
        stock.setCardSize(size);
        stock.setChrtId(size.getChrtId());
        stock.setAmount(amount);
        stock.setSyncedAt(OffsetDateTime.now());
        return stock;
    }

    private WbAnalyticsProductSnapshotEntity snapshot(WbCardEntity card, LocalDate start, LocalDate end, String currency) {
        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setSelectedStartDate(start);
        snapshot.setSelectedEndDate(end);
        snapshot.setPastStartDate(start.minusDays(end.toEpochDay() - start.toEpochDay() + 1));
        snapshot.setPastEndDate(start.minusDays(1));
        snapshot.setSelectedOpenCount(10L);
        snapshot.setSelectedOrderCount(2L);
        snapshot.setSelectedOrderSum(2000L);
        snapshot.setCurrency(currency);
        snapshot.setSyncedAt(OffsetDateTime.now());
        return snapshot;
    }

    private WbAnalyticsProductHistoryEntity history(WbCardEntity card, LocalDate date) {
        WbAnalyticsProductHistoryEntity history = new WbAnalyticsProductHistoryEntity();
        history.setShop(shop);
        history.setCard(card);
        history.setNmId(card.getNmId());
        history.setTitle(card.getTitle());
        history.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        history.setBucketDate(date);
        history.setOrderCount(1L);
        history.setOpenCount(10L);
        history.setOrderSum(1000L);
        history.setCartToOrderConversion(20);
        history.setAddToCartConversion(30);
        history.setSyncedAt(OffsetDateTime.now());
        return history;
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
        recommendation.setRiskLevel(priority == RecommendationPriority.LOW ? AiRiskLevel.LOW : AiRiskLevel.HIGH);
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

    private WbSyncLogEntity syncLog(String syncName, OffsetDateTime startedAt, SyncStatus status) {
        WbSyncLogEntity log = new WbSyncLogEntity();
        log.setShop(shop);
        log.setSyncName(syncName);
        log.setStartedAt(startedAt);
        log.setFinishedAt(startedAt.plusMinutes(5));
        log.setStatus(status);
        log.setRecordsProcessed(10);
        return log;
    }
}
