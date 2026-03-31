package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.SeoOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeoOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_recommendation_sharpening_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_recommendation_sharpening_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_recommendation_sharpening_verification",
        "spring.flyway.schemas=live_recommendation_sharpening_verification",
        "spring.flyway.create-schemas=true",
        "sync.scheduler.initial-delay=24h",
        "monitoring.scheduler.initial-delay=24h",
        "monitoring.scheduler.fixed-delay=24h"
})
class LiveRecommendationSharpeningVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveRecommendationSharpeningVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_recommendation_sharpening_verification";

    @Autowired private DataSource dataSource;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtUtils jwtUtils;
    @Autowired private WbUserRepository userRepository;
    @Autowired private WbShopRepository shopRepository;
    @Autowired private WbCardRepository cardRepository;
    @Autowired private WbWarehouseRepository warehouseRepository;
    @Autowired private WbStockLevelRepository stockLevelRepository;
    @Autowired private WbAnalyticsProductSnapshotRepository snapshotRepository;
    @Autowired private com.tuandev.wb_agent_be.domain.repository.WbSeoOpportunityRepository seoOpportunityRepository;

    @Test
    void verifyRealSkuProblemsProduceSharperRecommendations() throws Exception {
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
                .email("live-recommendation-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Live Recommendation Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(523880111L);
        card.setImtId(8877111L);
        card.setTitle("Live Recommendation Coat");
        card.setDescription("Live recommendation verification card.");
        card.setBrand("North");
        card.setSubjectName("Coat");
        card.setIsActive(true);
        card.addSize(size(88011L, "S", "44"));
        card.addSize(size(88012L, "M", "46"));
        card = cardRepository.save(card);

        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setName("Warehouse A");
        warehouse.setWbWarehouseId(9911L);
        warehouse.setIsActive(true);
        warehouse.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        warehouse = warehouseRepository.save(warehouse);

        saveStock(shop, card, card.getSizes().get(0), warehouse, 0);
        saveStock(shop, card, card.getSizes().get(1), warehouse, 1);

        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        snapshot.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        snapshot.setSelectedOpenCount(130L);
        snapshot.setSelectedCartCount(8L);
        snapshot.setSelectedOrderCount(1L);
        snapshot.setSelectedBuyoutCount(1L);
        snapshot.setSelectedAddToCartPercent(4);
        snapshot.setSelectedCartToOrderPercent(8);
        snapshot.setSelectedBuyoutPercent(80);
        snapshot.setCurrency("RUB");
        snapshot.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        snapshotRepository.save(snapshot);

        WbSeoOpportunityEntity seo = new WbSeoOpportunityEntity();
        seo.setShop(shop);
        seo.setCard(card);
        seo.setNmId(card.getNmId());
        seo.setProductTitle(card.getTitle());
        seo.setCardActive(true);
        seo.setOpportunityType(SeoOpportunityType.WEAK_LISTING_METADATA);
        seo.setScore(82);
        seo.setReasonSummary("Thin listing");
        seo.setSuggestedOptimizationFocus("Improve title and description");
        seo.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        seo.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        seo.setSignals(Map.of("coverage", "low"));
        seo.setCreatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        seo.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        seoOpportunityRepository.save(seo);

        mockMvc.perform(post("/api/shops/{shopId}/sku-problems/recompute", shop.getShopId())
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_open_problems", greaterThanOrEqualTo(2)));

        String summaryJson = mockMvc.perform(get("/api/shops/{shopId}/sku-problems/summary", shop.getShopId())
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode summary = objectMapper.readTree(summaryJson);

        String recommendationsJson = mockMvc.perform(get("/api/shops/{shopId}/recommendations", shop.getShopId())
                        .param("sourceType", "SKU_PROBLEM")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.items[0].source_type").value("SKU_PROBLEM"))
                .andExpect(jsonPath("$.items[0].linked_problem_type").exists())
                .andExpect(jsonPath("$.items[0].nm_id").value(card.getNmId()))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode recommendations = objectMapper.readTree(recommendationsJson);
        JsonNode firstRecommendation = recommendations.path("items").get(0);

        log.info(
                "LIVE_RECOMMENDATION_SHARPENING_EVIDENCE shopId={} problems={} recommendations={} topActionType={} topProblemType={}",
                shop.getShopId(),
                summary.path("total_open_problems").asInt(),
                recommendations.path("total_elements").asInt(),
                firstRecommendation.path("suggested_action").asText(),
                firstRecommendation.path("linked_problem_type").asText()
        );
    }

    private WbCardSizeEntity size(long chrtId, String techSize, String wbSize) {
        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setChrtId(chrtId);
        size.setTechSize(techSize);
        size.setWbSize(wbSize);
        return size;
    }

    private void saveStock(WbShopEntity shop, WbCardEntity card, WbCardSizeEntity size, WbWarehouseEntity warehouse, int amount) {
        WbStockLevelEntity stock = new WbStockLevelEntity();
        stock.setShop(shop);
        stock.setCard(card);
        stock.setCardSize(size);
        stock.setWarehouse(warehouse);
        stock.setChrtId(size.getChrtId());
        stock.setAmount(amount);
        stock.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        stockLevelRepository.save(stock);
    }
}
