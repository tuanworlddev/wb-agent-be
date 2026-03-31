package com.tuandev.wb_agent_be;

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
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeoOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSkuProblemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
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
import java.util.Map;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SkuProblemApiIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WbUserRepository userRepository;
    @Autowired private WbShopRepository shopRepository;
    @Autowired private WbCardRepository cardRepository;
    @Autowired private WbWarehouseRepository warehouseRepository;
    @Autowired private WbStockLevelRepository stockLevelRepository;
    @Autowired private WbAnalyticsProductSnapshotRepository snapshotRepository;
    @Autowired private WbSeoOpportunityRepository seoOpportunityRepository;
    @Autowired private WbRecommendationRepository recommendationRepository;
    @Autowired private WbSkuProblemRepository skuProblemRepository;
    @Autowired private JwtUtils jwtUtils;

    private String jwt;
    private Long shopId;
    private Long cardId;
    private Long nmId;

    @BeforeEach
    void setUp() {
        recommendationRepository.deleteAll();
        skuProblemRepository.deleteAll();
        seoOpportunityRepository.deleteAll();
        snapshotRepository.deleteAll();
        stockLevelRepository.deleteAll();
        warehouseRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("sku-problems@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Problem Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(701001L);
        card.setImtId(880001L);
        card.setTitle("Problem Coat");
        card.setBrand("North");
        card.setSubjectName("Coat");
        card.setIsActive(true);
        card.addSize(size(9901L, "S", "44"));
        card.addSize(size(9902L, "M", "46"));
        card = cardRepository.save(card);
        cardId = card.getId();
        nmId = card.getNmId();

        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setName("Warehouse A");
        warehouse.setWbWarehouseId(3001L);
        warehouse.setIsActive(true);
        warehouse.setSyncedAt(OffsetDateTime.parse("2026-03-30T08:00:00Z"));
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
        snapshot.setSelectedOpenCount(120L);
        snapshot.setSelectedCartCount(8L);
        snapshot.setSelectedOrderCount(1L);
        snapshot.setSelectedBuyoutCount(1L);
        snapshot.setSelectedAddToCartPercent(4);
        snapshot.setSelectedCartToOrderPercent(8);
        snapshot.setSelectedBuyoutPercent(80);
        snapshot.setCurrency("RUB");
        snapshot.setSyncedAt(OffsetDateTime.parse("2026-03-30T08:00:00Z"));
        snapshotRepository.save(snapshot);

        WbSeoOpportunityEntity seo = new WbSeoOpportunityEntity();
        seo.setShop(shop);
        seo.setCard(card);
        seo.setNmId(card.getNmId());
        seo.setProductTitle(card.getTitle());
        seo.setCardActive(true);
        seo.setOpportunityType(SeoOpportunityType.WEAK_LISTING_METADATA);
        seo.setScore(81);
        seo.setReasonSummary("Listing content is thin.");
        seo.setSuggestedOptimizationFocus("Improve title and description");
        seo.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        seo.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        seo.setSignals(Map.of("coverage", "low"));
        seo.setCreatedAt(OffsetDateTime.parse("2026-03-30T08:00:00Z"));
        seo.setUpdatedAt(OffsetDateTime.parse("2026-03-30T08:00:00Z"));
        seoOpportunityRepository.save(seo);
    }

    @Test
    void recomputeAndReadSkuProblems_returnsProblemFactsAndSummary() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/sku-problems/recompute", shopId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_open_problems", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.counts_by_problem_type.OUT_OF_STOCK_RISK", is(1)));

        mockMvc.perform(get("/api/shops/{shopId}/sku-problems", shopId)
                        .param("status", "OPEN")
                        .param("sort", "SCORE_DESC")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.items[0].nm_id", is(nmId.intValue())))
                .andExpect(jsonPath("$.items[0].suggested_action").exists());

        mockMvc.perform(get("/api/shops/{shopId}/sku-problems/summary", shopId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_open_problems", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.top_critical_items").exists());
    }

    @Test
    void skuProblemDetail_returnsSignalsAndRelatedRecommendation() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/sku-problems/recompute", shopId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk());

        Long problemId = skuProblemRepository.findAll().stream()
                .filter(problem -> problem.getNmId().equals(nmId))
                .findFirst()
                .orElseThrow()
                .getId();

        mockMvc.perform(get("/api/shops/{shopId}/sku-problems/{id}", shopId, problemId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product_title", is("Problem Coat")))
                .andExpect(jsonPath("$.signals.suggestedActionType").exists())
                .andExpect(jsonPath("$.related_recommendation.id").exists())
                .andExpect(jsonPath("$.related_recommendation.title").isNotEmpty());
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
        stock.setSyncedAt(OffsetDateTime.parse("2026-03-30T08:00:00Z"));
        stockLevelRepository.save(stock);
    }
}
