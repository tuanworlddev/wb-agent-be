package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceListResponse;
import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAdsIntelligenceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAdsIntelligenceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeoOpportunityRepository;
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
class AdsIntelligenceApiIntegrationTest {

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
    private WbSeoOpportunityRepository seoOpportunityRepository;

    @Autowired
    private WbAdsIntelligenceRepository adsIntelligenceRepository;

    @Autowired
    private JwtUtils jwtUtils;

    private String jwt;
    private Long shopId;
    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        adsIntelligenceRepository.deleteAll();
        seoOpportunityRepository.deleteAll();
        stockLevelRepository.deleteAll();
        historyRepository.deleteAll();
        snapshotRepository.deleteAll();
        warehouseRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("ads@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Ads Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        seedCardsInventoryAndAnalytics();
    }

    @Test
    void adsIntelligence_returnsPersistedRankedFilteredResultsWithoutDuplicatesAcrossRefreshes() throws Exception {
        String firstResponseJson = mockMvc.perform(get("/api/shops/{shopId}/ads-intelligence", shopId)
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

        AdsIntelligenceListResponse firstResponse = objectMapper.readValue(firstResponseJson, AdsIntelligenceListResponse.class);
        Map<String, AdsCandidateType> candidateByTitle = firstResponse.items().stream()
                .collect(Collectors.toMap(item -> item.productTitle(), item -> item.candidateType()));

        assertEquals(6, firstResponse.totalElements());
        assertEquals(6, firstResponse.items().size());
        assertTrue(firstResponse.items().get(0).score() >= firstResponse.items().get(1).score());
        assertEquals(AdsCandidateType.READY_TO_PROMOTE, candidateByTitle.get("Ready Coat Winter Performance Edition"));
        assertEquals(AdsCandidateType.DO_NOT_PROMOTE_LOW_STOCK, candidateByTitle.get("Low Stock Tee Everyday Essential"));
        assertEquals(AdsCandidateType.DO_NOT_PROMOTE_WEAK_CONVERSION, candidateByTitle.get("Weak Conversion Jacket Travel Shell"));
        assertEquals(AdsCandidateType.FIX_LISTING_BEFORE_ADS, candidateByTitle.get("Thin Listing Boots"));
        assertEquals(AdsCandidateType.SEASONAL_TEST_CANDIDATE, candidateByTitle.get("Trendy Sweater Seasonal Knit Layer"));
        assertEquals(AdsCandidateType.WARM_UP_CANDIDATE, candidateByTitle.get("Warm Up Gloves Everyday Thermal Gear"));

        String lowStockResponseJson = mockMvc.perform(get("/api/shops/{shopId}/ads-intelligence", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("candidateType", "DO_NOT_PROMOTE_LOW_STOCK")
                        .param("sort", "SCORE_DESC"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        AdsIntelligenceListResponse lowStockResponse = objectMapper.readValue(lowStockResponseJson, AdsIntelligenceListResponse.class);
        assertEquals(1, lowStockResponse.totalElements());
        assertEquals("Low Stock Tee Everyday Essential", lowStockResponse.items().getFirst().productTitle());

        String pagedResponseJson = mockMvc.perform(get("/api/shops/{shopId}/ads-intelligence", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("activeOnly", "true")
                        .param("minScore", "60")
                        .param("sort", "SCORE_DESC")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        AdsIntelligenceListResponse pagedResponse = objectMapper.readValue(pagedResponseJson, AdsIntelligenceListResponse.class);
        assertEquals(2, pagedResponse.size());
        assertEquals(0, pagedResponse.page());
        assertTrue(pagedResponse.totalElements() >= 2);
        assertEquals(2, pagedResponse.items().size());
        assertTrue(pagedResponse.items().get(0).score() >= pagedResponse.items().get(1).score());

        List<WbAdsIntelligenceEntity> firstRun = adsIntelligenceRepository.findAllByShop_ShopId(shopId);
        Set<Long> firstIds = firstRun.stream().map(WbAdsIntelligenceEntity::getId).collect(Collectors.toSet());
        Set<Long> firstNmIds = firstRun.stream().map(WbAdsIntelligenceEntity::getNmId).collect(Collectors.toSet());

        assertEquals(6, firstRun.size());
        assertEquals(6, firstNmIds.size());
        assertTrue(firstRun.stream().anyMatch(entity -> entity.getCandidateType() == AdsCandidateType.FIX_LISTING_BEFORE_ADS
                && entity.getProductTitle().equals("Thin Listing Boots")));
        assertTrue(firstRun.stream().anyMatch(entity -> entity.getCandidateType() == AdsCandidateType.DO_NOT_PROMOTE_WEAK_CONVERSION
                && entity.getProductTitle().equals("Weak Conversion Jacket Travel Shell")));

        mockMvc.perform(get("/api/shops/{shopId}/ads-intelligence", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("sort", "UPDATED_AT_DESC"))
                .andExpect(status().isOk());

        List<WbAdsIntelligenceEntity> secondRun = adsIntelligenceRepository.findAllByShop_ShopId(shopId);
        Set<Long> secondIds = secondRun.stream().map(WbAdsIntelligenceEntity::getId).collect(Collectors.toSet());

        assertEquals(6, secondRun.size());
        assertEquals(firstIds, secondIds);
    }

    private void seedCardsInventoryAndAnalytics() {
        WbCardEntity ready = card(41001L, 51001L, "Ready Coat Winter Performance Edition", true,
                "Performance winter coat with detailed insulation, fit guidance, commuter use cases, and material notes so the listing is strong enough to support both conversion and paid traffic safely.",
                4, 4);
        WbCardEntity lowStock = card(41002L, 51002L, "Low Stock Tee Everyday Essential", true,
                "Everyday cotton tee with clear sizing guidance, fabric detail, and wear scenarios, but inventory is intentionally low so it should not be promoted yet.",
                3, 3);
        WbCardEntity weakConversion = card(41003L, 51003L, "Weak Conversion Jacket Travel Shell", true,
                "Travel shell jacket with strong listing detail, practical feature descriptions, and enough product context, but the current funnel quality is still too weak for efficient ad spend.",
                3, 3);
        WbCardEntity thinListing = card(41004L, 51004L, "Thin Listing Boots", true,
                "Short copy",
                1, 1);
        WbCardEntity seasonal = card(41005L, 51005L, "Trendy Sweater Seasonal Knit Layer", true,
                "Seasonal knit layer with richer product detail, occasion notes, and material context, making it suitable for a controlled advertising test when trend signals improve.",
                3, 3);
        WbCardEntity warmUp = card(41006L, 51006L, "Warm Up Gloves Everyday Thermal Gear", true,
                "Thermal gloves with clear feature detail, sizing guidance, and practical positioning; the product is acceptable but still needs more commercial proof before aggressive promotion.",
                3, 3);

        WbWarehouseEntity warehouse = warehouse("Primary Warehouse", 801L);
        stockLevelRepository.save(stock(ready, ready.getSizes().getFirst(), warehouse, 24));
        stockLevelRepository.save(stock(lowStock, lowStock.getSizes().getFirst(), warehouse, 2));
        stockLevelRepository.save(stock(weakConversion, weakConversion.getSizes().getFirst(), warehouse, 18));
        stockLevelRepository.save(stock(thinListing, thinListing.getSizes().getFirst(), warehouse, 15));
        stockLevelRepository.save(stock(seasonal, seasonal.getSizes().getFirst(), warehouse, 10));
        stockLevelRepository.save(stock(warmUp, warmUp.getSizes().getFirst(), warehouse, 9));

        snapshotRepository.save(snapshot(ready, 140L, 28L, 10L, 8L, 14, 31, 82, 18, 10));
        snapshotRepository.save(snapshot(lowStock, 42L, 6L, 3L, 2L, 10, 28, 80, 3, 2));
        snapshotRepository.save(snapshot(weakConversion, 160L, 7L, 2L, 1L, 4, 9, 45, 8, 2));
        snapshotRepository.save(snapshot(thinListing, 35L, 5L, 2L, 1L, 8, 18, 65, 5, 3));
        snapshotRepository.save(snapshot(seasonal, 28L, 6L, 2L, 1L, 8, 18, 60, 20, 12));
        snapshotRepository.save(snapshot(warmUp, 15L, 2L, 1L, 0L, 6, 12, 0, 4, 1));

        historyRepository.save(history(ready, LocalDate.of(2026, 3, 23), 35L, 5L));
        historyRepository.save(history(weakConversion, LocalDate.of(2026, 3, 24), 40L, 1L));
        historyRepository.save(history(seasonal, LocalDate.of(2026, 3, 25), 32L, 2L));
        historyRepository.save(history(warmUp, LocalDate.of(2026, 3, 26), 6L, 0L));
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
        card.setBrand("North");
        card.setSubjectName("Outerwear");
        card.setPhotos(jsonList("photo", photoCount));
        card.setCharacteristics(jsonList("attribute", characteristicCount));
        card.setIsActive(isActive);
        card.addSize(size(chrtId, "M", "46"));
        return cardRepository.save(card);
    }

    private List<Map<String, Object>> jsonList(String keyPrefix, int count) {
        return java.util.stream.IntStream.range(0, count)
                .mapToObj(index -> Map.<String, Object>of("name", keyPrefix + "-" + index))
                .toList();
    }

    private WbCardSizeEntity size(Long chrtId, String techSize, String wbSize) {
        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setChrtId(chrtId);
        size.setTechSize(techSize);
        size.setWbSize(wbSize);
        return size;
    }

    private WbWarehouseEntity warehouse(String name, Long warehouseId) {
        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setName(name);
        warehouse.setWbWarehouseId(warehouseId);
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
        stock.setSyncedAt(OffsetDateTime.parse("2026-03-29T07:00:00Z"));
        return stock;
    }

    private WbAnalyticsProductSnapshotEntity snapshot(WbCardEntity card,
                                                      long openCount,
                                                      long cartCount,
                                                      long orderCount,
                                                      long buyoutCount,
                                                      int addToCartPercent,
                                                      int cartToOrderPercent,
                                                      int buyoutPercent,
                                                      int openDynamic,
                                                      int orderDynamic) {
        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setBrandName(card.getBrand());
        snapshot.setSubjectName(card.getSubjectName());
        snapshot.setCurrency("RUB");
        snapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        snapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        snapshot.setPastStartDate(LocalDate.of(2026, 2, 1));
        snapshot.setPastEndDate(LocalDate.of(2026, 2, 28));
        snapshot.setSelectedOpenCount(openCount);
        snapshot.setSelectedCartCount(cartCount);
        snapshot.setSelectedOrderCount(orderCount);
        snapshot.setSelectedBuyoutCount(buyoutCount);
        snapshot.setSelectedAddToCartPercent(addToCartPercent);
        snapshot.setSelectedCartToOrderPercent(cartToOrderPercent);
        snapshot.setSelectedBuyoutPercent(buyoutPercent);
        snapshot.setComparisonOpenCountDynamic(openDynamic);
        snapshot.setComparisonOrderCountDynamic(orderDynamic);
        snapshot.setSelectedMetrics(Map.of("openCount", openCount));
        snapshot.setPastMetrics(Map.of("openCount", Math.max(0, openCount - 10)));
        snapshot.setComparisonMetrics(Map.of("openCountDynamic", openDynamic));
        snapshot.setSyncedAt(OffsetDateTime.parse("2026-03-29T07:10:00Z"));
        return snapshot;
    }

    private WbAnalyticsProductHistoryEntity history(WbCardEntity card, LocalDate bucketDate, long openCount, long orderCount) {
        WbAnalyticsProductHistoryEntity history = new WbAnalyticsProductHistoryEntity();
        history.setShop(shop);
        history.setCard(card);
        history.setNmId(card.getNmId());
        history.setTitle(card.getTitle());
        history.setBrandName(card.getBrand());
        history.setSubjectName(card.getSubjectName());
        history.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        history.setBucketDate(bucketDate);
        history.setCurrency("RUB");
        history.setOpenCount(openCount);
        history.setOrderCount(orderCount);
        history.setSyncedAt(OffsetDateTime.parse("2026-03-29T07:11:00Z"));
        return history;
    }
}
