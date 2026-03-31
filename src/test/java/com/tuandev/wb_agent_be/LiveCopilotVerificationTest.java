package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskRequest;
import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskResponse;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationSourceType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyTimeHorizon;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSkuProblemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockSnapshotItemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.service.AiOrchestratorService;
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.StocksSyncService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_copilot_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_copilot_verification",
        "spring.flyway.schemas=live_copilot_verification",
        "spring.flyway.create-schemas=true",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveCopilotVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveCopilotVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_copilot_verification";

    @Autowired
    private DataSource dataSource;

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
    private WbRecommendationRepository recommendationRepository;

    @Autowired
    private WbActionPlanRepository actionPlanRepository;

    @Autowired
    private WbStrategyRepository strategyRepository;

    @Autowired
    private WbSkuProblemRepository skuProblemRepository;

    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;

    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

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

    @Test
    void verifyLiveCopilotAnswersAreGroundedInPersistedShopContext() {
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

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-copilot-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest shopRequest = new ShopRequest();
            shopRequest.setName("Live Copilot Verification Shop " + UUID.randomUUID());
            shopRequest.setWbApiKey(wbToken);
            shopId = shopService.createShop(user.getUserId(), shopRequest).getShopId();

            cardsSyncService.syncCards(user.getUserId(), shopId, 10, true);
            var syncedSizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream().limit(5).toList();
            assertFalse(syncedSizes.isEmpty(), "Expected synced card sizes");

            stocksSyncService.syncStocks(user.getUserId(), shopId, syncedSizes.size(), 1);
            analyticsSyncService.syncAnalytics(user.getUserId(), shopId, 5, 30, true);

            WbShopEntity shop = shopRepository.findById(shopId).orElseThrow();
            WbCardEntity card = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream().findFirst().orElseThrow();

            WbSkuProblemEntity problem = new WbSkuProblemEntity();
            problem.setShop(shop);
            problem.setCard(card);
            problem.setNmId(card.getNmId());
            problem.setProblemType(SkuProblemType.LOW_CONVERSION);
            problem.setSeverity(SkuProblemSeverity.HIGH);
            problem.setScore(82);
            problem.setTitle("Low conversion on " + safeTitle(card));
            problem.setSummary("Traffic exists but this SKU is not converting cleanly.");
            problem.setReason("Operational review shows this SKU needs listing-focused attention before more demand.");
            problem.setSuggestedAction("PREPARE_LISTING_UPDATE");
            problem.setSignals(Map.of("source", "live_verification", "nmId", card.getNmId()));
            problem.setStatus(SkuProblemStatus.OPEN);
            problem.setFirstDetectedAt(OffsetDateTime.now());
            problem.setLastDetectedAt(OffsetDateTime.now());
            problem.setCreatedAt(OffsetDateTime.now());
            problem.setUpdatedAt(OffsetDateTime.now());
            problem = skuProblemRepository.save(problem);

            WbRecommendationEntity recommendation = new WbRecommendationEntity();
            recommendation.setShop(shop);
            recommendation.setSourceType(RecommendationSourceType.SKU_PROBLEM);
            recommendation.setSkuProblem(problem);
            recommendation.setIntent(AiAnalysisIntent.SLOW_MOVERS);
            recommendation.setPriority(RecommendationPriority.HIGH);
            recommendation.setRiskLevel(com.tuandev.wb_agent_be.domain.entity.AiRiskLevel.HIGH);
            recommendation.setStatus(RecommendationStatus.OPEN);
            recommendation.setTitle("Fix conversion blockers on " + safeTitle(card));
            recommendation.setSummary("A concrete SKU problem is already open and should be worked first.");
            recommendation.setReason("The problem layer already flagged this SKU as low conversion.");
            recommendation.setSuggestedAction("PREPARE_LISTING_UPDATE");
            recommendation.setDedupeKey("live-copilot-" + card.getNmId());
            recommendation.setProblemType(SkuProblemType.LOW_CONVERSION);
            recommendation.setNmId(card.getNmId());
            recommendation.setCardId(card.getId());
            recommendation.setCreatedAt(OffsetDateTime.now());
            recommendation.setUpdatedAt(OffsetDateTime.now());
            recommendation = recommendationRepository.save(recommendation);

            WbActionPlanEntity actionPlan = new WbActionPlanEntity();
            actionPlan.setShop(shop);
            actionPlan.setSourceType(ActionPlanSourceType.SYSTEM);
            actionPlan.setIntent(ActionPlanIntent.LISTING_OPTIMIZATION);
            actionPlan.setActionType(ActionType.PREPARE_LISTING_UPDATE);
            actionPlan.setTargetType(ActionTargetType.RECOMMENDATION);
            actionPlan.setTargetId(recommendation.getId());
            actionPlan.setTitle("Prepare listing update for " + safeTitle(card));
            actionPlan.setReasonSummary("Use the prepared listing update before adding more traffic.");
            actionPlan.setProposedPayload(Map.of("nmId", card.getNmId()));
            actionPlan.setRiskLevel(ActionPlanRiskLevel.MEDIUM);
            actionPlan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
            actionPlan.setExecutionMode(ActionExecutionMode.MANUAL_ONLY);
            actionPlan.setCreatedAt(OffsetDateTime.now());
            actionPlan.setUpdatedAt(OffsetDateTime.now());
            actionPlan.setPolicyDetails(Map.of("approvalRequired", true));
            actionPlan.setPlanningDetails(Map.of("sequencingOrder", 1));
            actionPlan.setContextDetails(Map.of(
                    "linkedRecommendationId", recommendation.getId(),
                    "linkedProblemId", problem.getId(),
                    "linkedProblemType", problem.getProblemType().name(),
                    "linkedProblemStatus", problem.getStatus().name(),
                    "nmId", card.getNmId(),
                    "cardId", card.getId(),
                    "productTitle", safeTitle(card),
                    "brand", card.getBrand(),
                    "subjectName", card.getSubjectName()
            ));
            actionPlan = actionPlanRepository.save(actionPlan);
            Long actionPlanId = actionPlan.getId();

            WbStrategyEntity strategy = new WbStrategyEntity();
            strategy.setShop(shop);
            strategy.setStrategyType(StrategyType.OPTIMIZATION);
            strategy.setTitle("Improve conversion proof first");
            strategy.setSummary("Merchandising work should come before promotion.");
            strategy.setPriorityScore(75);
            strategy.setRiskLevel(ActionPlanRiskLevel.MEDIUM);
            strategy.setTimeHorizon(StrategyTimeHorizon.SHORT);
            strategy.setFocusProducts(List.of(Map.of("card_id", card.getId(), "nm_id", card.getNmId())));
            strategy.setSupportingSignals(Map.of("plannedActionOrder", List.of("PREPARE_LISTING_UPDATE")));
            strategy.setStatus(StrategyStatus.ACTIVE);
            strategy.setCreatedAt(OffsetDateTime.now());
            strategy.setUpdatedAt(OffsetDateTime.now());
            strategyRepository.save(strategy);

            CopilotAskRequest first = new CopilotAskRequest();
            first.setQuestion("What should I fix today?");
            first.setLimit(4);

            CopilotAskRequest second = new CopilotAskRequest();
            second.setQuestion("Why is this action recommended?");
            second.setActionPlanId(actionPlanId);
            second.setLimit(4);

            CopilotAskResponse firstResponse = aiOrchestratorService.askCopilot(user.getUserId(), shopId, first);
            CopilotAskResponse secondResponse = aiOrchestratorService.askCopilot(user.getUserId(), shopId, second);

            assertNotNull(firstResponse.analysisId());
            assertNotNull(secondResponse.analysisId());
            assertFalse(firstResponse.summary().isBlank());
            assertFalse(secondResponse.summary().isBlank());
            assertTrue(firstResponse.linkedProblems().stream().anyMatch(item -> item.nmId() != null && item.nmId().equals(card.getNmId())));
            assertTrue(secondResponse.linkedActions().stream().anyMatch(item -> item.id().equals(actionPlanId)));
            assertEquals(2L, analysisRequestRepository.count());
            assertEquals(2L, aiRecommendationRepository.count());

            log.info(
                    "LIVE_COPILOT_EVIDENCE shopId={} intents={} topAnswerSummary=\"{}\" linkedProblems={} linkedActions={}",
                    shopId,
                    List.of(firstResponse.intent().name(), secondResponse.intent().name()),
                    sanitize(firstResponse.summary(), 240),
                    firstResponse.linkedProblems().size(),
                    secondResponse.linkedActions().size()
            );
        } finally {
            aiRecommendationRepository.deleteAll();
            analysisRequestRepository.deleteAll();
            actionPlanRepository.deleteAll();
            recommendationRepository.deleteAll();
            skuProblemRepository.deleteAll();
            strategyRepository.deleteAll();
            stockSnapshotItemRepository.deleteAll();
            stockLevelRepository.deleteAll();
            warehouseRepository.deleteAll();
            cardSizeRepository.deleteAll();
            cardRepository.deleteAll();
            syncLogRepository.deleteAll();
            syncStateRepository.deleteAll();
            credentialsRepository.deleteAll();
            if (shopId != null) {
                shopRepository.deleteById(shopId);
            }
            userRepository.deleteById(user.getUserId());
            flyway.clean();
        }
    }

    private String safeTitle(WbCardEntity card) {
        return card.getTitle() == null || card.getTitle().isBlank() ? "NM " + card.getNmId() : card.getTitle();
    }

    private String sanitize(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return "";
        }
        String normalized = value.replaceAll("[\\r\\n\\t]+", " ").replaceAll("\\s{2,}", " ").trim();
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength) + "...";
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
}
