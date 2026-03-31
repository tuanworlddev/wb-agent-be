package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorTargetEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchChunkEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchDocumentEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchSourceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorTargetRepository;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchDocumentRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_research_augmented_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_research_augmented_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_research_augmented_verification",
        "spring.flyway.schemas=live_research_augmented_verification",
        "spring.flyway.create-schemas=true",
        "sync.lock-prefix=live-research-augmented",
        "workflows.temporal.enabled=false",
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
        "research.ingestion.internal-document-root=src/test/resources/research",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveResearchAugmentedReasoningVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveResearchAugmentedReasoningVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_research_augmented_verification";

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
    private WbControlPlaneConfigRepository controlPlaneConfigRepository;
    @Autowired
    private WbResearchSourceRepository researchSourceRepository;
    @Autowired
    private WbResearchDocumentRepository researchDocumentRepository;
    @Autowired
    private WbResearchChunkRepository researchChunkRepository;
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
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyResearchAugmentedStrategyAndCompetitorReasoningAgainstRealShopData() throws Exception {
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
        clearLocks(1L);

        WbUserEntity admin = userRepository.save(WbUserEntity.builder()
                .email("live-admin-research-augmented-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                .email("live-seller-research-augmented-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        String adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());
        String sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());

        Long shopId = null;
        try {
            updateControlPlaneFeatureFlag(adminJwt, ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION, true);
            updateControlPlanePolicy(adminJwt, ControlPlaneConfigKey.ALLOWED_RESEARCH_SOURCES, "[\"INTERNAL_DOCUMENT\"]");

            createAndIngestInternalSource(adminJwt, "strategy-guidance.md", "Strategy guidance");
            createAndIngestInternalSource(adminJwt, "competitor-guidance.md", "Competitor guidance");
            seedBlockedResearchChunk();

            ShopRequest request = new ShopRequest();
            request.setName("Live Research Augmented Shop " + UUID.randomUUID());
            request.setWbApiKey(wbToken);
            shopId = shopService.createShop(seller.getUserId(), request).getShopId();
            clearLocks(shopId);

            cardsSyncService.syncCards(seller.getUserId(), shopId, 10, true);
            List<WbCardSizeEntity> sizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream()
                    .limit(5)
                    .toList();
            assertFalse(sizes.isEmpty(), "Expected synced sizes before research-augmented verification");
            stocksSyncService.syncStocks(seller.getUserId(), shopId, sizes.size(), 1);
            analyticsSyncService.syncAnalytics(seller.getUserId(), shopId, 5, 30, true);

            WbCardEntity firstCard = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream()
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Expected at least one seller card"));

            forceLowStock(firstCard.getId(), shopId);
            seedCompetitorSnapshot(firstCard, shopId);
            ReflectionTestUtils.invokeMethod(
                    competitorIntelligenceService,
                    "rebuildInsightsFromPersistedSnapshots",
                    shopRepository.findById(shopId).orElseThrow()
            );

            String strategyJson = mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", shopId)
                            .header("Authorization", "Bearer " + sellerJwt)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            String competitorJson = mockMvc.perform(get("/api/shops/{shopId}/competitor-insights", shopId)
                            .header("Authorization", "Bearer " + sellerJwt)
                            .param("sort", "SCORE_DESC")
                            .param("page", "0")
                            .param("size", "10"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            JsonNode strategy = objectMapper.readTree(strategyJson).path("items").get(0);
            JsonNode competitor = objectMapper.readTree(competitorJson).path("items").get(0);

            assertEquals("STRATEGY_GENERATION", strategy.path("supporting_signals").path("researchRuntimePath").asText());
            assertEquals("INTERNAL_DOCUMENT", strategy.path("supporting_signals").path("usedResearchSourceTypes").get(0).asText());
            assertTrue(strategyJson.contains("Strategy guidance"), "Strategy response should show approved research source");
            assertFalse(strategyJson.contains("Blocked market note"), "Strategy response must not leak blocked research");

            assertEquals("COMPETITOR_REASONING", competitor.path("supporting_signals").path("researchRuntimePath").asText());
            assertEquals("INTERNAL_DOCUMENT", competitor.path("supporting_signals").path("usedResearchSourceTypes").get(0).asText());
            assertTrue(competitorJson.contains("Competitor guidance"), "Competitor response should show approved research source");
            assertFalse(competitorJson.contains("Blocked market note"), "Competitor response must not leak blocked research");
            assertFalse(strategyJson.contains(wbToken), "Strategy response must not leak WB token");
            assertFalse(competitorJson.contains(wbToken), "Competitor response must not leak WB token");
            assertTrue(strategyRepository.countByShop_ShopId(shopId) >= 1, "Expected persisted strategy rows");
            assertTrue(competitorInsightRepository.findAllByShop_ShopId(shopId).size() >= 1, "Expected persisted competitor insight rows");

            log.info("LIVE_RESEARCH_AUGMENTED_REQUEST_SCOPE shopId={} cardsLimit=10 stockSizeLimit=5 warehouseLimit=1 analyticsLimit=5 periodDays=30 allowedSources=[INTERNAL_DOCUMENT]",
                    shopId);
            log.info("LIVE_RESEARCH_AUGMENTED_DB_STATE sources={} chunks={} strategies={} competitorInsights={} actionPlans={}",
                    researchSourceRepository.count(),
                    researchChunkRepository.count(),
                    strategyRepository.countByShop_ShopId(shopId),
                    competitorInsightRepository.findAllByShop_ShopId(shopId).size(),
                    actionPlanRepository.countByShop_ShopId(shopId));
            log.info("LIVE_RESEARCH_AUGMENTED_EVIDENCE strategyResearch={} competitorResearch={} sourceTypes={} blockedSourceExcluded=true",
                    strategy.path("supporting_signals").hasNonNull("researchRuntimePath"),
                    competitor.path("supporting_signals").hasNonNull("researchRuntimePath"),
                    strategy.path("supporting_signals").path("usedResearchSourceTypes"));
        } finally {
            if (shopId != null) {
                clearLocks(shopId);
                strategyActionPlanRepository.deleteAll();
                strategyRepository.deleteAll();
                actionPlanRepository.deleteAll();
                competitorInsightRepository.deleteAll();
                competitorSnapshotRepository.deleteAll();
                competitorTargetRepository.deleteAll();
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
            } else {
                clearLocks(1L);
            }
            researchChunkRepository.deleteAll();
            researchDocumentRepository.deleteAll();
            researchSourceRepository.deleteAll();
            controlPlaneConfigRepository.deleteAll();
            userRepository.deleteById(admin.getUserId());
            userRepository.deleteById(seller.getUserId());
            flyway.clean();
        }
    }

    private void forceLowStock(Long cardId, Long shopId) {
        List<WbStockLevelEntity> levels = stockLevelRepository
                .findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId)
                .stream()
                .filter(level -> level.getCard().getId().equals(cardId))
                .toList();
        assertFalse(levels.isEmpty(), "Expected stock levels for the synced seller card");
        levels.forEach(level -> level.setAmount(0));
        stockLevelRepository.saveAll(levels);
    }

    private void seedCompetitorSnapshot(WbCardEntity sellerCard, Long shopId) {
        OffsetDateTime now = OffsetDateTime.now();

        WbCompetitorTargetEntity target = new WbCompetitorTargetEntity();
        target.setShop(shopRepository.findById(shopId).orElseThrow());
        target.setSellerCard(sellerCard);
        target.setSellerNmId(sellerCard.getNmId());
        target.setCompetitorNmId(sellerCard.getNmId());
        target.setCompetitorUrl("https://www.wildberries.ru/catalog/" + sellerCard.getNmId() + "/detail.aspx");
        target.setKeywordLabel(sellerCard.getTitle());
        target.setCategoryLabel("live-research-augmented");
        target.setIsActive(true);
        target.setCreatedAt(now);
        target.setUpdatedAt(now);
        target = competitorTargetRepository.save(target);

        WbCompetitorSnapshotEntity snapshot = new WbCompetitorSnapshotEntity();
        snapshot.setShop(target.getShop());
        snapshot.setSellerCard(sellerCard);
        snapshot.setSellerNmId(sellerCard.getNmId());
        snapshot.setCompetitorTarget(target);
        snapshot.setCompetitorNmId(target.getCompetitorNmId());
        snapshot.setTitle(sellerCard.getTitle() + " competitor");
        snapshot.setPrice(new BigDecimal("1999.00"));
        snapshot.setRating(new BigDecimal("4.90"));
        snapshot.setReviewCount(180);
        snapshot.setImageCount(Math.max(6, sellerCard.getPhotos() == null ? 0 : sellerCard.getPhotos().size() + 3));
        snapshot.setAttributeRichness(Math.max(4, sellerCard.getCharacteristics() == null ? 0 : sellerCard.getCharacteristics().size() + 2));
        snapshot.setKeywordLabel(sellerCard.getTitle());
        snapshot.setCategoryLabel("live-research-augmented");
        snapshot.setRawPayload(Map.of("source", "live-test"));
        snapshot.setObservedAt(now);
        snapshot.setCreatedAt(now);
        snapshot.setUpdatedAt(now);
        competitorSnapshotRepository.save(snapshot);
    }

    private void createAndIngestInternalSource(String adminJwt, String sourceReference, String title) throws Exception {
        String createResponse = mockMvc.perform(post("/api/admin/research-sources")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "source_type", "INTERNAL_DOCUMENT",
                                "source_reference", sourceReference,
                                "title", title,
                                "enabled", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long sourceId = objectMapper.readTree(createResponse).get("id").asLong();
        mockMvc.perform(post("/api/admin/research-sources/{id}/ingest", sourceId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk());
    }

    private void seedBlockedResearchChunk() {
        OffsetDateTime now = OffsetDateTime.now().plusMinutes(2);

        WbResearchSourceEntity source = new WbResearchSourceEntity();
        source.setSourceType(ResearchSourceType.APPROVED_MARKET_REFERENCE);
        source.setSourceReference("https://example.com/blocked-market-reference");
        source.setTitle("Blocked market note");
        source.setEnabled(true);
        source.setIngestionStatus(ResearchIngestionStatus.INDEXED);
        source.setLastContentChecksum("blocked-checksum");
        source.setContentVersion(1L);
        source.setFetchedAt(now);
        source.setIndexedAt(now);
        source.setNormalizedMetadata(Map.of("title", "Blocked market note"));
        source.setCreatedByUserId(1L);
        source.setUpdatedByUserId(1L);
        source.setCreatedAt(now);
        source.setUpdatedAt(now);
        source = researchSourceRepository.save(source);

        WbResearchDocumentEntity document = new WbResearchDocumentEntity();
        document.setSource(source);
        document.setContentChecksum("blocked-checksum");
        document.setContentVersion(1L);
        document.setParsedText("inventory recovery low stock restock conversion blockers competitor listing quality content richness image richness review strength");
        document.setNormalizedMetadata(Map.of("title", "Blocked market note"));
        document.setIndexedAt(now);
        document.setCreatedAt(now);
        document.setUpdatedAt(now);
        document = researchDocumentRepository.save(document);

        WbResearchChunkEntity chunk = new WbResearchChunkEntity();
        chunk.setSource(source);
        chunk.setDocument(document);
        chunk.setChunkIndex(0);
        chunk.setContentChecksum("blocked-checksum");
        chunk.setChunkText(document.getParsedText());
        chunk.setNormalizedMetadata(Map.of("title", "Blocked market note"));
        chunk.setCreatedAt(now);
        chunk.setUpdatedAt(now);
        researchChunkRepository.save(chunk);
    }

    private void updateControlPlanePolicy(String adminJwt, ControlPlaneConfigKey key, String jsonValue) throws Exception {
        mockMvc.perform(put("/api/admin/control-plane/policies/{key}", key)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", objectMapper.readTree(jsonValue), "enabled", true))))
                .andExpect(status().isOk());
    }

    private void updateControlPlaneFeatureFlag(String adminJwt, ControlPlaneConfigKey key, boolean value) throws Exception {
        mockMvc.perform(put("/api/admin/control-plane/feature-flags/{key}", key)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", value, "enabled", true))))
                .andExpect(status().isOk());
    }

    private String liveWbToken() {
        String explicit = System.getenv("WB_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("WB_API_KEY");
    }

    private void clearLocks(Long shopId) {
        redisTemplate.delete(
                "live-research-augmented:shop-sync:" + shopId,
                "live-research-augmented:shop-monitoring:" + shopId
        ).block();
    }
}
