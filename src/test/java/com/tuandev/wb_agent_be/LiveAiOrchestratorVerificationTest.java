package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalysisResponse;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockSnapshotItemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.service.AiContextDataService;
import com.tuandev.wb_agent_be.service.AiOrchestratorService;
import com.tuandev.wb_agent_be.service.AiPromptBuilder;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_ai_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_ai_verification",
        "spring.flyway.schemas=live_ai_verification",
        "spring.flyway.create-schemas=true",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveAiOrchestratorVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveAiOrchestratorVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_ai_verification";
    private static final int CARD_LIMIT = 10;
    private static final int STOCK_SIZE_LIMIT = 5;
    private static final int STOCK_WAREHOUSE_LIMIT = 1;
    private static final int ANALYTICS_LIMIT = 5;
    private static final int ANALYTICS_PERIOD_DAYS = 30;
    private static final int AI_LIMIT = 5;
    private static final int AI_WINDOW_DAYS = 30;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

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
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Autowired
    private WbAnalyticsProductHistoryRepository historyRepository;

    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;

    @Autowired
    private WbAiRecommendationRepository recommendationRepository;

    @Autowired
    private WbRecommendationRepository dashboardRecommendationRepository;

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
    private AiPromptBuilder aiPromptBuilder;

    @Autowired
    private AiOrchestratorService aiOrchestratorService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void verifyLiveGeminiAnalysisWithRealSyncedShopData() {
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
                .email("live-ai-proof-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest shopRequest = new ShopRequest();
            shopRequest.setName("Live AI Verification Shop " + UUID.randomUUID());
            shopRequest.setWbApiKey(wbToken);
            shopId = shopService.createShop(user.getUserId(), shopRequest).getShopId();

            cardsSyncService.syncCards(user.getUserId(), shopId, CARD_LIMIT, true);

            List<WbCardSizeEntity> syncedSizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream()
                    .limit(STOCK_SIZE_LIMIT)
                    .toList();
            assertFalse(syncedSizes.isEmpty(), "Expected real card sizes before live AI verification");

            stocksSyncService.syncStocks(user.getUserId(), shopId, syncedSizes.size(), STOCK_WAREHOUSE_LIMIT);
            analyticsSyncService.syncAnalytics(user.getUserId(), shopId, ANALYTICS_LIMIT, ANALYTICS_PERIOD_DAYS, true);

            AiAnalyzeRequest aiRequest = new AiAnalyzeRequest();
            aiRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
            aiRequest.setWindowDays(AI_WINDOW_DAYS);
            aiRequest.setLimit(AI_LIMIT);
            aiRequest.setFilters(Map.of());

            TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
            Long ownedShopId = shopId;
            AiAnalysisResponse response = transactionTemplate.execute(status ->
                    aiOrchestratorService.analyzeShop(user.getUserId(), ownedShopId, aiRequest)
            );
            assertNotNull(response);

            WbAiAnalysisRequestEntity savedRequest = analysisRequestRepository.findById(response.analysisId()).orElseThrow();
            List<WbAiRecommendationEntity> savedRecommendations = recommendationRepository.findAll();
            List<WbRecommendationEntity> dashboardRecommendations = dashboardRecommendationRepository.findAll();
            assertEquals(1, savedRecommendations.size(), "Expected exactly one persisted AI recommendation");
            assertFalse(dashboardRecommendations.isEmpty(), "Expected dashboard recommendation items to be persisted");
            WbAiRecommendationEntity savedRecommendation = savedRecommendations.getFirst();
            String prompt = aiPromptBuilder.buildPrompt(savedRequest.getIntent(), savedRequest.getContextJson());

            List<WbCardEntity> cards = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
            List<WbStockLevelEntity> stockLevels = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId);
            List<WbAnalyticsProductSnapshotEntity> snapshots = snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
            List<WbAnalyticsProductHistoryEntity> historyRows = historyRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(shopId);

            String responseJson = objectMapper.writeValueAsString(response);
            String persistedOutputJson = objectMapper.writeValueAsString(savedRecommendation.getRawResponse());
            int candidateCount = extractCandidateCount(savedRequest.getContextJson());

            assertEquals(AiAnalysisStatus.COMPLETED, savedRequest.getStatus());
            assertNull(savedRequest.getErrorMessage(), "Live AI analysis should not persist a parse or execution error");
            assertNotNull(savedRequest.getCompletedAt());
            assertNotNull(savedRequest.getContextJson());
            assertTrue(savedRequest.getContextJson().containsKey("products"));
            assertFalse(prompt.contains(wbToken), "AI prompt must not contain WB token");
            assertFalse(prompt.contains(geminiApiKey), "AI prompt must not contain Gemini API key");
            assertFalse(response.summary().isBlank(), "Gemini summary should not be blank");
            assertNotNull(response.riskLevel(), "risk_level must be present in parsed response");
            assertNotNull(savedRecommendation.getRiskLevel(), "Persisted recommendation must keep risk_level");
            assertNotNull(savedRecommendation.getRawResponse(), "Persisted raw Gemini response must be recorded");
            assertTrue(savedRecommendation.getRawResponse().containsKey("summary"), "Gemini response must contain summary");
            assertTrue(savedRecommendation.getRawResponse().containsKey("key_findings"), "Gemini response must contain key_findings");
            assertTrue(savedRecommendation.getRawResponse().containsKey("reasons"), "Gemini response must contain reasons");
            assertTrue(savedRecommendation.getRawResponse().containsKey("suggested_actions"), "Gemini response must contain suggested_actions");
            assertTrue(savedRecommendation.getRawResponse().containsKey("risk_level"), "Gemini response must contain risk_level");
            assertTrue(objectMapper.readTree(responseJson).hasNonNull("summary"));
            assertTrue(objectMapper.readTree(responseJson).has("key_findings"));
            assertTrue(objectMapper.readTree(responseJson).has("reasons"));
            assertTrue(objectMapper.readTree(responseJson).has("suggested_actions"));
            assertTrue(objectMapper.readTree(responseJson).hasNonNull("risk_level"));
            assertFalse(responseJson.contains(wbToken), "API response must not leak WB token");
            assertFalse(persistedOutputJson.contains(wbToken), "Persisted AI output must not leak WB token");
            assertFalse(persistedOutputJson.contains(geminiApiKey), "Persisted AI output must not leak Gemini key");

            log.info(
                    "LIVE_AI_REQUEST_SUMMARY shopId={} intent={} windowDays={} limit={} cards={} sizes={} stockLevels={} analyticsSnapshots={} analyticsHistory={} candidateCount={} promptChars={} promptExcerpt={}",
                    shopId,
                    savedRequest.getIntent(),
                    AI_WINDOW_DAYS,
                    AI_LIMIT,
                    cards.size(),
                    syncedSizes.size(),
                    stockLevels.size(),
                    snapshots.size(),
                    historyRows.size(),
                    candidateCount,
                    prompt.length(),
                    sanitizeText(prompt, 1200)
            );
            log.info(
                    "LIVE_AI_GEMINI_RESPONSE analysisId={} model={} riskLevel={} summary={} keyFindingsCount={} reasonsCount={} suggestedActionsCount={} rawResponse={}",
                    response.analysisId(),
                    savedRecommendation.getModelName(),
                    response.riskLevel(),
                    response.summary(),
                    response.keyFindings().size(),
                    response.reasons().size(),
                    response.suggestedActions().size(),
                    sanitizeText(persistedOutputJson, 1200)
            );
            log.info(
                    "LIVE_AI_DB_PERSISTENCE requests={} recommendations={} requestStatus={} completedAt={} persistedSummary={} persistedRiskLevel={}",
                    analysisRequestRepository.count(),
                    dashboardRecommendationRepository.count(),
                    savedRequest.getStatus(),
                    savedRequest.getCompletedAt(),
                    sanitizeText(savedRecommendation.getSummary(), 300),
                    savedRecommendation.getRiskLevel()
            );
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize live AI verification output", ex);
        } finally {
            dashboardRecommendationRepository.deleteAll();
            recommendationRepository.deleteAll();
            analysisRequestRepository.deleteAll();
            stockSnapshotItemRepository.deleteAll();
            stockLevelRepository.deleteAll();
            warehouseRepository.deleteAll();
            historyRepository.deleteAll();
            snapshotRepository.deleteAll();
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

    @SuppressWarnings("unchecked")
    private int extractCandidateCount(Map<String, Object> contextJson) {
        Object products = contextJson.get("products");
        if (products instanceof List<?> list) {
            return list.size();
        }
        return 0;
    }

    private String sanitizeText(String value, int maxLength) {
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
        String explicit = System.getenv("GEMINI_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("GEMINI_API_KEY");
    }
}
