package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorInsightEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorTargetEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorTargetRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockSnapshotItemRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_competitor_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_competitor_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_competitor_verification",
        "spring.flyway.schemas=live_competitor_verification",
        "spring.flyway.create-schemas=true",
        "sync.lock-prefix=live-competitor",
        "competitor.request-delay=0ms",
        "competitor.stale-after=6h",
        "competitor.max-targets-per-refresh=1",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveCompetitorIntelligenceVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveCompetitorIntelligenceVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_competitor_verification";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MockMvc mockMvc;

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
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

    @Autowired
    private ShopService shopService;

    @Autowired
    private CompetitorIntelligenceService competitorIntelligenceService;

    @Autowired
    private CardsSyncService cardsSyncService;

    @Autowired
    private StocksSyncService stocksSyncService;

    @Autowired
    private AnalyticsSyncService analyticsSyncService;

    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyLiveCompetitorIntelligenceFromRealShopData() throws Exception {
        String token = liveToken();
        Assumptions.assumeTrue(token != null && !token.isBlank(), "WB live token is required");

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        flyway.clean();
        flyway.migrate();
        clearShopSyncLocks(1L);

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-competitor-proof-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest request = new ShopRequest();
            request.setName("Live Competitor Verification Shop " + UUID.randomUUID());
            request.setWbApiKey(token);
            shopId = shopService.createShop(user.getUserId(), request).getShopId();
            clearShopSyncLocks(shopId);

            cardsSyncService.syncCards(user.getUserId(), shopId, 10, true);

            List<WbCardSizeEntity> sizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream()
                    .limit(5)
                    .toList();
            assertFalse(sizes.isEmpty(), "Expected synced sizes before live competitor verification");

            stocksSyncService.syncStocks(user.getUserId(), shopId, sizes.size(), 1);
            analyticsSyncService.syncAnalytics(user.getUserId(), shopId, 5, 30, true);

            WbCardEntity card = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream()
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Expected at least one seller card before live competitor verification"));

            String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

            mockMvc.perform(post("/api/shops/{shopId}/competitor-targets", shopId)
                            .header("Authorization", "Bearer " + jwt)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "seller_card_id": %d,
                                      "competitor_nm_id": %d,
                                      "competitor_url": "https://www.wildberries.ru/catalog/%d/detail.aspx",
                                      "keyword_label": %s,
                                      "category_label": "live-proof"
                                    }
                                    """.formatted(
                                            card.getId(),
                                            card.getNmId(),
                                            card.getNmId(),
                                            objectMapper.writeValueAsString(
                                                    card.getTitle() != null && !card.getTitle().isBlank()
                                                            ? card.getTitle()
                                                            : "nmId " + card.getNmId()
                                            )
                                    )))
                    .andExpect(status().isCreated());

            ReflectionTestUtils.invokeMethod(
                    competitorIntelligenceService,
                    "refreshCurrentState",
                    shopRepository.findById(shopId).orElseThrow(() -> new IllegalStateException("Expected persisted shop"))
            );

            String firstResponseJson = mockMvc.perform(get("/api/shops/{shopId}/competitor-insights", shopId)
                            .header("Authorization", "Bearer " + jwt)
                            .param("sort", "SCORE_DESC")
                            .param("page", "0")
                            .param("size", "10"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            JsonNode firstResponse = objectMapper.readTree(firstResponseJson);
            List<WbCompetitorTargetEntity> targets = competitorTargetRepository.findAllByShop_ShopIdOrderByUpdatedAtDesc(shopId);
            List<WbCompetitorSnapshotEntity> snapshots = competitorSnapshotRepository.findAllByShop_ShopId(shopId);
            var persistedSignals = competitorInsightRepository.findCompetitorSignalsByShopId(
                    shopId,
                    analyticsSnapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shopId)
                            .orElseThrow(() -> new IllegalStateException("Expected latest analytics snapshot window"))
                            .getSelectedStartDate(),
                    analyticsSnapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shopId)
                            .orElseThrow(() -> new IllegalStateException("Expected latest analytics snapshot window"))
                            .getSelectedEndDate()
            );
            List<WbCompetitorInsightEntity> firstRows = competitorInsightRepository.findAllByShop_ShopId(shopId);
            Set<Long> firstIds = firstRows.stream().map(WbCompetitorInsightEntity::getId).collect(Collectors.toSet());

            String secondResponseJson = mockMvc.perform(get("/api/shops/{shopId}/competitor-insights", shopId)
                            .header("Authorization", "Bearer " + jwt)
                            .param("sort", "UPDATED_AT_DESC")
                            .param("page", "0")
                            .param("size", "10"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            JsonNode secondResponse = objectMapper.readTree(secondResponseJson);
            List<WbCompetitorInsightEntity> secondRows = competitorInsightRepository.findAllByShop_ShopId(shopId);
            Set<Long> sellerNmIds = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream()
                    .map(WbCardEntity::getNmId)
                    .collect(Collectors.toSet());
            Long ownedShopId = shopId;

            assertEquals(1, targets.size());
            assertFalse(snapshots.isEmpty(), "Expected persisted competitor snapshot rows");
            assertFalse(persistedSignals.isEmpty(), "Expected persisted competitor signal projections");
            assertFalse(firstRows.isEmpty(), "Expected persisted competitor insight rows");
            assertEquals(firstIds, secondRows.stream().map(WbCompetitorInsightEntity::getId).collect(Collectors.toSet()));
            assertEquals(firstRows.size(), secondRows.size());
            assertEquals(firstRows.size(), firstRows.stream().map(WbCompetitorInsightEntity::getNmId).collect(Collectors.toSet()).size());
            assertTrue(firstRows.stream().allMatch(row -> row.getShop().getShopId().equals(ownedShopId)));
            assertTrue(firstRows.stream().allMatch(row -> sellerNmIds.contains(row.getNmId())));
            assertTrue(firstRows.stream().allMatch(row -> row.getScore() >= 0 && row.getScore() <= 100));
            assertTrue(firstResponse.path("total_elements").asInt() >= 1);
            assertTrue(secondResponse.path("total_elements").asInt() >= 1);
            assertFalse(firstResponseJson.contains(token), "Response must not leak WB token");
            assertFalse(secondResponseJson.contains(token), "Response must not leak WB token");

            log.info("LIVE_COMPETITOR_REQUEST_SCOPE shopId={} cardsLimit=10 stockSizeLimit=5 warehouseLimit=1 analyticsLimit=5 periodDays=30 competitorTargets=1",
                    shopId);
            log.info("LIVE_COMPETITOR_DB_STATE cards={} competitorTargets={} competitorSnapshots={} competitorInsights={}",
                    cardRepository.countByShop_ShopId(shopId),
                    targets.size(),
                    snapshots.size(),
                    firstRows.size());
            log.info("LIVE_COMPETITOR_EVIDENCE returned={} persisted={} topScore={} topPricePosition={} topContentStrength={} topTitle={}",
                    firstResponse.path("items").size(),
                    firstRows.size(),
                    firstRows.getFirst().getScore(),
                    firstRows.getFirst().getPricePosition(),
                    firstRows.getFirst().getContentStrength(),
                    firstRows.getFirst().getProductTitle());
        } finally {
            if (shopId != null) {
                clearShopSyncLocks(shopId);
            } else {
                clearShopSyncLocks(1L);
            }
            if (shopId != null) {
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
            }
            userRepository.deleteById(user.getUserId());
            flyway.clean();
        }
    }

    private String liveToken() {
        String explicit = System.getenv("WB_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("WB_API_KEY");
    }

    private void clearShopSyncLocks(Long shopId) {
        redisTemplate.delete("live-competitor:sync:cards:lock:" + shopId).block();
        redisTemplate.delete("live-competitor:sync:stocks:lock:" + shopId).block();
        redisTemplate.delete("live-competitor:sync:analytics:lock:" + shopId).block();
    }
}
