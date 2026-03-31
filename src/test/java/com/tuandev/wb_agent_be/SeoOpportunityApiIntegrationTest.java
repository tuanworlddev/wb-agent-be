package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.SeoOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeoOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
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

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SeoOpportunityApiIntegrationTest {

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
    private WbSeoOpportunityRepository seoOpportunityRepository;

    @Autowired
    private JwtUtils jwtUtils;

    private String jwt;
    private Long shopId;
    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        seoOpportunityRepository.deleteAll();
        stockLevelRepository.deleteAll();
        historyRepository.deleteAll();
        snapshotRepository.deleteAll();
        warehouseRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("seo@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("SEO Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        seedCardsInventoryAndAnalytics();
    }

    @Test
    void seoOpportunities_returnsPersistedRankedFilteredResults() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/seo-opportunities", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("sort", "SCORE_DESC")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_elements", greaterThanOrEqualTo(4)))
                .andExpect(jsonPath("$.items[0].opportunity_type", is("HIGH_TRAFFIC_LOW_CONVERSION")))
                .andExpect(jsonPath("$.items[0].score", greaterThanOrEqualTo(80)))
                .andExpect(jsonPath("$.items[0].product_title", is("Thin Listing Jacket")))
                .andExpect(jsonPath("$.items[0].signals.openCount", is(160)))
                .andExpect(jsonPath("$.items[1].product_title", is("Thin Listing Jacket")));

        mockMvc.perform(get("/api/shops/{shopId}/seo-opportunities", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("type", "INACTIVE_BUT_DEMANDED")
                        .param("sort", "SCORE_DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_elements", is(1)))
                .andExpect(jsonPath("$.items[0].opportunity_type", is("INACTIVE_BUT_DEMANDED")))
                .andExpect(jsonPath("$.items[0].product_title", is("Dormant Boots")));

        List<WbSeoOpportunityEntity> persisted = seoOpportunityRepository.findAllByShop_ShopId(shopId);
        long thinListingOpportunities = persisted.stream()
                .filter(opportunity -> opportunity.getNmId().equals(31001L))
                .count();

        org.junit.jupiter.api.Assertions.assertTrue(thinListingOpportunities >= 3);
        org.junit.jupiter.api.Assertions.assertTrue(persisted.stream()
                .anyMatch(opportunity -> opportunity.getOpportunityType() == SeoOpportunityType.INACTIVE_BUT_DEMANDED));
    }

    private void seedCardsInventoryAndAnalytics() {
        WbCardEntity thinListing = new WbCardEntity();
        thinListing.setShop(shop);
        thinListing.setNmId(31001L);
        thinListing.setImtId(41001L);
        thinListing.setTitle("Thin Listing Jacket");
        thinListing.setDescription("Short copy");
        thinListing.setBrand("North");
        thinListing.setSubjectName("Jacket");
        thinListing.setPhotos(List.of(Map.of("big", "photo-1")));
        thinListing.setCharacteristics(List.of(Map.of("name", "Color")));
        thinListing.setIsActive(true);
        thinListing.addSize(size(51001L, "S", "44"));
        thinListing = cardRepository.save(thinListing);

        WbCardEntity dormantDemand = new WbCardEntity();
        dormantDemand.setShop(shop);
        dormantDemand.setNmId(31002L);
        dormantDemand.setImtId(41002L);
        dormantDemand.setTitle("Dormant Boots");
        dormantDemand.setDescription("Long enough description for the card so metadata is not the main issue.");
        dormantDemand.setBrand("North");
        dormantDemand.setSubjectName("Boots");
        dormantDemand.setPhotos(List.of(
                Map.of("big", "p1"),
                Map.of("big", "p2"),
                Map.of("big", "p3")
        ));
        dormantDemand.setCharacteristics(List.of(
                Map.of("name", "Color"),
                Map.of("name", "Material"),
                Map.of("name", "Season")
        ));
        dormantDemand.setIsActive(false);
        dormantDemand.addSize(size(51002L, "M", "45"));
        dormantDemand = cardRepository.save(dormantDemand);

        WbCardEntity healthyCard = new WbCardEntity();
        healthyCard.setShop(shop);
        healthyCard.setNmId(31003L);
        healthyCard.setImtId(41003L);
        healthyCard.setTitle("Healthy Gloves");
        healthyCard.setDescription("This listing already has a fuller description with useful detail for buyers.");
        healthyCard.setBrand("North");
        healthyCard.setSubjectName("Gloves");
        healthyCard.setPhotos(List.of(
                Map.of("big", "p1"),
                Map.of("big", "p2"),
                Map.of("big", "p3"),
                Map.of("big", "p4")
        ));
        healthyCard.setCharacteristics(List.of(
                Map.of("name", "Color"),
                Map.of("name", "Material"),
                Map.of("name", "Season")
        ));
        healthyCard.setIsActive(true);
        healthyCard.addSize(size(51003L, "L", "46"));
        healthyCard = cardRepository.save(healthyCard);

        WbWarehouseEntity warehouse = warehouse("Primary Warehouse", 701L);
        stockLevelRepository.save(stock(thinListing, thinListing.getSizes().getFirst(), warehouse, 12));
        stockLevelRepository.save(stock(dormantDemand, dormantDemand.getSizes().getFirst(), warehouse, 0));
        stockLevelRepository.save(stock(healthyCard, healthyCard.getSizes().getFirst(), warehouse, 7));

        snapshotRepository.save(snapshot(thinListing, 160L, 8L, 1L, 4, 12));
        snapshotRepository.save(snapshot(dormantDemand, 45L, 7L, 2L, 16, 32));
        snapshotRepository.save(snapshot(healthyCard, 20L, 9L, 4L, 45, 44));

        historyRepository.save(history(thinListing, LocalDate.of(2026, 3, 20), 60L, 2L));
        historyRepository.save(history(dormantDemand, LocalDate.of(2026, 3, 21), 18L, 1L));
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
                                                      int addToCartPercent,
                                                      int cartToOrderPercent) {
        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setBrandName(card.getBrand());
        snapshot.setSubjectName(card.getSubjectName());
        snapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        snapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        snapshot.setCurrency("RUB");
        snapshot.setSelectedOpenCount(openCount);
        snapshot.setSelectedCartCount(cartCount);
        snapshot.setSelectedOrderCount(orderCount);
        snapshot.setSelectedAddToCartPercent(addToCartPercent);
        snapshot.setSelectedCartToOrderPercent(cartToOrderPercent);
        snapshot.setComparisonOpenCountDynamic(18);
        snapshot.setSyncedAt(OffsetDateTime.parse("2026-03-29T07:05:00Z"));
        return snapshot;
    }

    private WbAnalyticsProductHistoryEntity history(WbCardEntity card, LocalDate bucketDate, long openCount, long orderCount) {
        WbAnalyticsProductHistoryEntity history = new WbAnalyticsProductHistoryEntity();
        history.setShop(shop);
        history.setCard(card);
        history.setNmId(card.getNmId());
        history.setTitle(card.getTitle());
        history.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        history.setBucketDate(bucketDate);
        history.setCurrency("RUB");
        history.setOpenCount(openCount);
        history.setOrderCount(orderCount);
        history.setSyncedAt(OffsetDateTime.parse("2026-03-29T07:06:00Z"));
        return history;
    }
}
