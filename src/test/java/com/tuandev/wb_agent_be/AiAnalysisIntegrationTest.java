package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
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
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AiAnalysisIntegrationTest {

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
    private WbAiRecommendationRepository recommendationRepository;

    @Autowired
    private WbRecommendationRepository dashboardRecommendationRepository;

    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    private GeminiAiClient geminiAiClient;

    private String jwt;
    private Long shopId;

    @BeforeEach
    void setUp() {
        dashboardRecommendationRepository.deleteAll();
        recommendationRepository.deleteAll();
        analysisRequestRepository.deleteAll();
        stockLevelRepository.deleteAll();
        historyRepository.deleteAll();
        snapshotRepository.deleteAll();
        warehouseRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("ai-owner@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("AI Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(1002L);
        card.setImtId(5002L);
        card.setTitle("Low Stock Denim");
        card.setBrand("North");
        card.setSubjectName("Jeans");
        card.setIsActive(true);

        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setChrtId(7002L);
        size.setTechSize("M");
        size.setWbSize("46");
        card.addSize(size);
        card = cardRepository.save(card);
        WbCardSizeEntity savedSize = card.getSizes().getFirst();

        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setWbWarehouseId(101L);
        warehouse.setName("Main Warehouse");
        warehouse.setIsActive(true);
        warehouse.setSyncedAt(OffsetDateTime.now());
        warehouse = warehouseRepository.save(warehouse);

        WbStockLevelEntity stock = new WbStockLevelEntity();
        stock.setShop(shop);
        stock.setWarehouse(warehouse);
        stock.setCard(card);
        stock.setCardSize(savedSize);
        stock.setChrtId(savedSize.getChrtId());
        stock.setAmount(2);
        stock.setSyncedAt(OffsetDateTime.now());
        stockLevelRepository.save(stock);

        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        snapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        snapshot.setSelectedOpenCount(90L);
        snapshot.setSelectedCartCount(25L);
        snapshot.setSelectedOrderCount(12L);
        snapshot.setSelectedOrderSum(12000L);
        snapshot.setSelectedCartToOrderPercent(18);
        snapshot.setComparisonOrderCountDynamic(25);
        snapshot.setCurrency("RUB");
        snapshot.setSyncedAt(OffsetDateTime.now());
        snapshotRepository.save(snapshot);

        historyRepository.save(history(shop, card, LocalDate.of(2026, 3, 27), 4L, 25L));
        historyRepository.save(history(shop, card, LocalDate.of(2026, 3, 28), 6L, 30L));

        when(geminiAiClient.generateStructuredAnalysis(anyString())).thenReturn("""
                {
                  "summary": "Low Stock Denim is at risk of stockout but still selling.",
                  "key_findings": ["Recent orders remain healthy", "Only 2 units are left"],
                  "reasons": ["The product has active demand signals", "Inventory coverage is thin"],
                  "suggested_actions": ["Replenish before scaling ads", "Monitor the next restock cycle closely"],
                  "risk_level": "HIGH"
                }
                """);
        when(geminiAiClient.modelName()).thenReturn("gemini-mock");
    }

    @Test
    void analyzeEndpoint_returnsStructuredJsonAndPersistsAnalysis() throws Exception {
        AiAnalyzeRequest request = new AiAnalyzeRequest();
        request.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        request.setWindowDays(7);
        request.setLimit(5);
        request.setFilters(Map.of("subjectNames", List.of("Jeans")));

        mockMvc.perform(post("/api/shops/{shopId}/ai/analyze", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.analysisId", notNullValue()))
                .andExpect(jsonPath("$.intent").value("INVENTORY_HEALTH"))
                .andExpect(jsonPath("$.summary").value("Low Stock Denim is at risk of stockout but still selling."))
                .andExpect(jsonPath("$.key_findings", hasSize(2)))
                .andExpect(jsonPath("$.reasons", hasSize(2)))
                .andExpect(jsonPath("$.suggested_actions", hasSize(2)))
                .andExpect(jsonPath("$.risk_level").value("HIGH"));

        List<WbAiAnalysisRequestEntity> savedRequests = analysisRequestRepository.findAll();
        List<WbAiRecommendationEntity> savedRecommendations = recommendationRepository.findAll();
        List<WbRecommendationEntity> dashboardRecommendations = dashboardRecommendationRepository.findAll();

        assertEquals(1, savedRequests.size());
        assertEquals(1, savedRecommendations.size());
        assertEquals(2, dashboardRecommendations.size());
        assertEquals(shopId, savedRequests.getFirst().getShop().getShopId());
        assertEquals(AiAnalysisIntent.INVENTORY_HEALTH, savedRequests.getFirst().getIntent());
        assertEquals("gemini-mock", savedRecommendations.getFirst().getModelName());
        assertTrue(dashboardRecommendations.stream().allMatch(recommendation -> recommendation.getDedupeKey() != null));
        assertTrue(dashboardRecommendations.stream().allMatch(recommendation -> recommendation.getUpdatedAt() != null));
        assertTrue(dashboardRecommendations.stream()
                .anyMatch(recommendation -> "Replenish before scaling ads".equals(recommendation.getSuggestedAction())));
        assertTrue(dashboardRecommendations.stream().allMatch(recommendation -> recommendation.getShop().getShopId().equals(shopId)));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> products = (List<Map<String, Object>>) savedRequests.getFirst().getContextJson().get("products");
        assertEquals(1, products.size());
        assertEquals(1002, ((Number) products.getFirst().get("nmId")).intValue());
        assertTrue(savedRecommendations.getFirst().getSummary().contains("Low Stock Denim"));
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
