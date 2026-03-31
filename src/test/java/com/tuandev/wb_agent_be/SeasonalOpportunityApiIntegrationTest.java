package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityListResponse;
import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SeasonalOpportunityApiIntegrationTest {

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
    private WbSeasonalOpportunityRepository seasonalOpportunityRepository;

    @Autowired
    private JwtUtils jwtUtils;

    private String jwt;
    private Long shopId;
    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        seasonalOpportunityRepository.deleteAll();
        stockLevelRepository.deleteAll();
        historyRepository.deleteAll();
        snapshotRepository.deleteAll();
        warehouseRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("seasonal-api@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Seasonal API Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        seedCardsInventoryAndAnalytics();
    }

    @Test
    void seasonalOpportunities_returnsPersistedRankedFilteredResultsWithoutDuplicatesAcrossRefreshes() throws Exception {
        String firstResponseJson = mockMvc.perform(get("/api/shops/{shopId}/seasonal-opportunities", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("sort", "SCORE_DESC")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.total_elements", is(6)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.items", hasSize(6)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        SeasonalOpportunityListResponse firstResponse = objectMapper.readValue(firstResponseJson, SeasonalOpportunityListResponse.class);
        Map<String, SeasonalOpportunityType> typeByTitle = firstResponse.items().stream()
                .collect(Collectors.toMap(item -> item.productTitle(), item -> item.seasonalType()));

        assertEquals(6, firstResponse.totalElements());
        assertEquals(6, firstResponse.items().size());
        assertTrue(firstResponse.items().get(0).score() >= firstResponse.items().get(1).score());
        assertEquals(SeasonalOpportunityType.PRE_SEASON_WARMUP, typeByTitle.get("Warmup Blazer Seasonal Edit"));
        assertEquals(SeasonalOpportunityType.IN_SEASON_PUSH, typeByTitle.get("Push Coat Seasonal Hero"));
        assertEquals(SeasonalOpportunityType.IN_SEASON_BUT_STOCK_RISK, typeByTitle.get("Risky Skirt Seasonal Stock"));
        assertEquals(SeasonalOpportunityType.IN_SEASON_BUT_WEAK_CONVERSION, typeByTitle.get("Weak Conversion Dress Seasonal"));
        assertEquals(SeasonalOpportunityType.POST_SEASON_DEPRIORITIZE, typeByTitle.get("Post Season Boots Carryover"));
        assertEquals(SeasonalOpportunityType.NO_CLEAR_SIGNAL, typeByTitle.get("Flat Signal Bag Everyday"));

        String risingResponseJson = mockMvc.perform(get("/api/shops/{shopId}/seasonal-opportunities", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("trendDirection", "RISING")
                        .param("sort", "SCORE_DESC"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        SeasonalOpportunityListResponse risingResponse = objectMapper.readValue(risingResponseJson, SeasonalOpportunityListResponse.class);
        assertEquals(4, risingResponse.totalElements());

        String filteredResponseJson = mockMvc.perform(get("/api/shops/{shopId}/seasonal-opportunities", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("type", "IN_SEASON_PUSH")
                        .param("activeOnly", "true")
                        .param("minScore", "70"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        SeasonalOpportunityListResponse filteredResponse = objectMapper.readValue(filteredResponseJson, SeasonalOpportunityListResponse.class);
        assertEquals(1, filteredResponse.totalElements());
        assertEquals("Push Coat Seasonal Hero", filteredResponse.items().getFirst().productTitle());
        assertEquals(SeasonalTrendDirection.RISING, filteredResponse.items().getFirst().trendDirection());

        List<WbSeasonalOpportunityEntity> firstRun = seasonalOpportunityRepository.findAllByShop_ShopId(shopId);
        Set<Long> firstIds = firstRun.stream().map(WbSeasonalOpportunityEntity::getId).collect(Collectors.toSet());
        Set<Long> firstNmIds = firstRun.stream().map(WbSeasonalOpportunityEntity::getNmId).collect(Collectors.toSet());

        assertEquals(6, firstRun.size());
        assertEquals(6, firstNmIds.size());

        mockMvc.perform(get("/api/shops/{shopId}/seasonal-opportunities", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("sort", "UPDATED_AT_DESC"))
                .andExpect(status().isOk());

        List<WbSeasonalOpportunityEntity> secondRun = seasonalOpportunityRepository.findAllByShop_ShopId(shopId);
        Set<Long> secondIds = secondRun.stream().map(WbSeasonalOpportunityEntity::getId).collect(Collectors.toSet());

        assertEquals(6, secondRun.size());
        assertEquals(firstIds, secondIds);
    }

    private void seedCardsInventoryAndAnalytics() {
        WbCardEntity warmup = card(51001L, 61001L, "Warmup Blazer Seasonal Edit", true,
                "Detailed blazer listing for a rising seasonal window with enough metadata and media to support early promotion.",
                4, 4);
        WbCardEntity push = card(51002L, 61002L, "Push Coat Seasonal Hero", true,
                "Hero seasonal coat with strong copy, imagery, and sizing detail for peak demand.",
                4, 4);
        WbCardEntity stockRisk = card(51003L, 61003L, "Risky Skirt Seasonal Stock", true,
                "Seasonal skirt with real demand but intentionally thin stock for risk testing.",
                3, 3);
        WbCardEntity weakConversion = card(51004L, 61004L, "Weak Conversion Dress Seasonal", true,
                "Seasonal dress with traffic but weak funnel quality that should not be pushed yet.",
                3, 3);
        WbCardEntity postSeason = card(51005L, 61005L, "Post Season Boots Carryover", true,
                "Carryover boots with enough metadata, but the trend is fading.",
                3, 3);
        WbCardEntity noSignal = card(51006L, 61006L, "Flat Signal Bag Everyday", true,
                "Everyday bag with no clear seasonal pattern.",
                3, 3);

        WbWarehouseEntity warehouse = warehouse("Seasonal Warehouse", 901L);
        stockLevelRepository.save(stock(warmup, warmup.getSizes().getFirst(), warehouse, 18));
        stockLevelRepository.save(stock(push, push.getSizes().getFirst(), warehouse, 30));
        stockLevelRepository.save(stock(stockRisk, stockRisk.getSizes().getFirst(), warehouse, 2));
        stockLevelRepository.save(stock(weakConversion, weakConversion.getSizes().getFirst(), warehouse, 20));
        stockLevelRepository.save(stock(postSeason, postSeason.getSizes().getFirst(), warehouse, 14));
        stockLevelRepository.save(stock(noSignal, noSignal.getSizes().getFirst(), warehouse, 10));

        snapshotRepository.save(snapshot(warmup, 24L, 5L, 1L, 8, 20, 18, 12));
        snapshotRepository.save(snapshot(push, 95L, 22L, 8L, 14, 32, 28, 22));
        snapshotRepository.save(snapshot(stockRisk, 82L, 14L, 5L, 10, 24, 20, 18));
        snapshotRepository.save(snapshot(weakConversion, 105L, 8L, 1L, 4, 9, 24, 15));
        snapshotRepository.save(snapshot(postSeason, 22L, 4L, 1L, 8, 20, -25, -18));
        snapshotRepository.save(snapshot(noSignal, 8L, 1L, 0L, 6, 12, 0, 0));

        historyRepository.save(history(warmup, LocalDate.of(2026, 3, 23), 8L, 0L));
        historyRepository.save(history(warmup, LocalDate.of(2026, 3, 27), 22L, 1L));
        historyRepository.save(history(push, LocalDate.of(2026, 3, 23), 25L, 2L));
        historyRepository.save(history(push, LocalDate.of(2026, 3, 27), 55L, 5L));
        historyRepository.save(history(stockRisk, LocalDate.of(2026, 3, 23), 18L, 1L));
        historyRepository.save(history(stockRisk, LocalDate.of(2026, 3, 27), 48L, 4L));
        historyRepository.save(history(weakConversion, LocalDate.of(2026, 3, 23), 28L, 1L));
        historyRepository.save(history(weakConversion, LocalDate.of(2026, 3, 27), 60L, 1L));
        historyRepository.save(history(postSeason, LocalDate.of(2026, 3, 23), 34L, 3L));
        historyRepository.save(history(postSeason, LocalDate.of(2026, 3, 27), 6L, 0L));
        historyRepository.save(history(noSignal, LocalDate.of(2026, 3, 23), 4L, 0L));
        historyRepository.save(history(noSignal, LocalDate.of(2026, 3, 27), 5L, 0L));
    }

    private WbCardEntity card(Long nmId,
                              Long chrtId,
                              String title,
                              boolean isActive,
                              String description,
                              int photoCount,
                              int characteristicCount) {
        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(nmId);
        card.setImtId(nmId + 10000);
        card.setTitle(title);
        card.setDescription(description);
        card.setVendorCode("VC-" + nmId);
        card.setSubjectName("Seasonal Subject");
        card.setSubjectId(120);
        card.setBrand("Brand");
        card.setIsActive(isActive);
        card.setPhotos(java.util.stream.IntStream.range(0, photoCount)
                .mapToObj(index -> Map.<String, Object>of("big", "https://img/" + nmId + "/" + index))
                .collect(Collectors.toList()));
        card.setCharacteristics(java.util.stream.IntStream.range(0, characteristicCount)
                .mapToObj(index -> Map.<String, Object>of("name", "Characteristic " + index, "value", "Value " + index))
                .collect(Collectors.toList()));
        card.setCreatedAt(OffsetDateTime.now().minusDays(5));
        card.setUpdatedAt(OffsetDateTime.now().minusDays(1));
        card.setSyncedAt(OffsetDateTime.now());
        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setCard(card);
        size.setChrtId(chrtId);
        size.setTechSize("M");
        size.setWbSize("44");
        size.setSkus(List.of("SKU-" + nmId));
        card.setSizes(new java.util.ArrayList<>(List.of(size)));
        return cardRepository.save(card);
    }

    private WbWarehouseEntity warehouse(String name, Long wbWarehouseId) {
        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setName(name);
        warehouse.setWbWarehouseId(wbWarehouseId);
        warehouse.setIsActive(true);
        warehouse.setSyncedAt(OffsetDateTime.now());
        return warehouseRepository.save(warehouse);
    }

    private WbStockLevelEntity stock(WbCardEntity card, WbCardSizeEntity size, WbWarehouseEntity warehouse, int amount) {
        WbStockLevelEntity stockLevel = new WbStockLevelEntity();
        stockLevel.setShop(shop);
        stockLevel.setWarehouse(warehouse);
        stockLevel.setCard(card);
        stockLevel.setCardSize(size);
        stockLevel.setChrtId(size.getChrtId());
        stockLevel.setAmount(amount);
        stockLevel.setSyncedAt(OffsetDateTime.now());
        return stockLevel;
    }

    private WbAnalyticsProductSnapshotEntity snapshot(WbCardEntity card,
                                                      long openCount,
                                                      long cartCount,
                                                      long orderCount,
                                                      int addToCartPercent,
                                                      int cartToOrderPercent,
                                                      int comparisonOpenDynamic,
                                                      int comparisonOrderDynamic) {
        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setVendorCode(card.getVendorCode());
        snapshot.setTitle(card.getTitle());
        snapshot.setBrandName(card.getBrand());
        snapshot.setSubjectName(card.getSubjectName());
        snapshot.setSubjectId(card.getSubjectId());
        snapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        snapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        snapshot.setPastStartDate(LocalDate.of(2026, 2, 1));
        snapshot.setPastEndDate(LocalDate.of(2026, 2, 28));
        snapshot.setSelectedOpenCount(openCount);
        snapshot.setSelectedCartCount(cartCount);
        snapshot.setSelectedOrderCount(orderCount);
        snapshot.setSelectedAddToCartPercent(addToCartPercent);
        snapshot.setSelectedCartToOrderPercent(cartToOrderPercent);
        snapshot.setComparisonOpenCountDynamic(comparisonOpenDynamic);
        snapshot.setComparisonOrderCountDynamic(comparisonOrderDynamic);
        snapshot.setCurrency("RUB");
        snapshot.setSyncedAt(OffsetDateTime.now());
        return snapshot;
    }

    private WbAnalyticsProductHistoryEntity history(WbCardEntity card, LocalDate bucketDate, long openCount, long orderCount) {
        WbAnalyticsProductHistoryEntity history = new WbAnalyticsProductHistoryEntity();
        history.setShop(shop);
        history.setCard(card);
        history.setNmId(card.getNmId());
        history.setVendorCode(card.getVendorCode());
        history.setTitle(card.getTitle());
        history.setBrandName(card.getBrand());
        history.setSubjectName(card.getSubjectName());
        history.setSubjectId(card.getSubjectId());
        history.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        history.setBucketDate(bucketDate);
        history.setOpenCount(openCount);
        history.setOrderCount(orderCount);
        history.setCartCount(Math.max(orderCount, 1));
        history.setAddToCartConversion(openCount == 0 ? 0 : (int) Math.round((history.getCartCount() * 100.0) / openCount));
        history.setCartToOrderConversion(history.getCartCount() == 0 ? 0 : (int) Math.round((orderCount * 100.0) / history.getCartCount()));
        history.setCurrency("RUB");
        history.setSyncedAt(OffsetDateTime.now());
        return history;
    }
}
