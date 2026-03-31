package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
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

import java.time.OffsetDateTime;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InventoryRiskApiIntegrationTest {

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
    private JwtUtils jwtUtils;

    private String jwt;
    private Long shopId;
    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        stockLevelRepository.deleteAll();
        warehouseRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("inventory-risks@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Inventory Risk Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        seedInventory();
    }

    @Test
    void inventoryRisks_returnsSortedOperationalQueue() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/inventory-risks", shopId)
                        .param("activeOnly", "true")
                        .param("sort", "SCORE_DESC")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()", is(3)))
                .andExpect(jsonPath("$.items[0].risk_type", is("OUT_OF_STOCK")))
                .andExpect(jsonPath("$.items[0].product_title", is("Out Coat")))
                .andExpect(jsonPath("$.items[1].risk_type", is("SIZE_GAP")))
                .andExpect(jsonPath("$.items[2].risk_type", is("LOW_STOCK")))
                .andExpect(jsonPath("$.items[0].supporting_signals.totalUnits", is(0)))
                .andExpect(jsonPath("$.items[2].supporting_signals.lowStockSizes", is(2)));
    }

    @Test
    void inventoryRisks_filtersByTypeAndPaginates() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/inventory-risks", shopId)
                        .param("type", "LOW_STOCK")
                        .param("activeOnly", "true")
                        .param("page", "0")
                        .param("size", "1")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()", is(1)))
                .andExpect(jsonPath("$.items[0].product_title", is("Low Coat")))
                .andExpect(jsonPath("$.total_elements", is(1)))
                .andExpect(jsonPath("$.total_pages", is(1)));
    }

    private void seedInventory() {
        WbWarehouseEntity warehouseA = warehouse("Warehouse A", 501L);
        WbWarehouseEntity warehouseB = warehouse("Warehouse B", 502L);

        WbCardEntity outCard = card("Out Coat", 7001L, true);
        outCard.addSize(size(9101L, "S", "44"));
        outCard.addSize(size(9102L, "M", "46"));
        outCard = cardRepository.save(outCard);

        WbCardEntity gapCard = card("Gap Coat", 7002L, true);
        gapCard.addSize(size(9201L, "S", "44"));
        gapCard.addSize(size(9202L, "M", "46"));
        gapCard.addSize(size(9203L, "L", "48"));
        gapCard = cardRepository.save(gapCard);

        WbCardEntity lowCard = card("Low Coat", 7003L, true);
        lowCard.addSize(size(9301L, "S", "44"));
        lowCard.addSize(size(9302L, "M", "46"));
        lowCard = cardRepository.save(lowCard);

        WbCardEntity healthyCard = card("Healthy Coat", 7004L, true);
        healthyCard.addSize(size(9401L, "S", "44"));
        healthyCard.addSize(size(9402L, "M", "46"));
        healthyCard = cardRepository.save(healthyCard);

        saveStock(outCard, outCard.getSizes().get(0), warehouseA, 0);
        saveStock(outCard, outCard.getSizes().get(1), warehouseA, 0);

        saveStock(gapCard, gapCard.getSizes().get(0), warehouseA, 0);
        saveStock(gapCard, gapCard.getSizes().get(1), warehouseA, 6);
        saveStock(gapCard, gapCard.getSizes().get(2), warehouseB, 5);

        saveStock(lowCard, lowCard.getSizes().get(0), warehouseA, 2);
        saveStock(lowCard, lowCard.getSizes().get(1), warehouseB, 2);

        saveStock(healthyCard, healthyCard.getSizes().get(0), warehouseA, 12);
        saveStock(healthyCard, healthyCard.getSizes().get(1), warehouseB, 14);
    }

    private WbCardEntity card(String title, long nmId, boolean isActive) {
        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(nmId);
        card.setImtId(nmId + 10000);
        card.setTitle(title);
        card.setBrand("North");
        card.setSubjectName("Coat");
        card.setIsActive(isActive);
        return card;
    }

    private WbCardSizeEntity size(long chrtId, String techSize, String wbSize) {
        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setChrtId(chrtId);
        size.setTechSize(techSize);
        size.setWbSize(wbSize);
        return size;
    }

    private WbWarehouseEntity warehouse(String name, long wbWarehouseId) {
        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setName(name);
        warehouse.setWbWarehouseId(wbWarehouseId);
        warehouse.setIsActive(true);
        warehouse.setSyncedAt(OffsetDateTime.parse("2026-03-29T08:00:00Z"));
        return warehouseRepository.save(warehouse);
    }

    private void saveStock(WbCardEntity card, WbCardSizeEntity size, WbWarehouseEntity warehouse, int amount) {
        WbStockLevelEntity stock = new WbStockLevelEntity();
        stock.setShop(shop);
        stock.setCard(card);
        stock.setCardSize(size);
        stock.setWarehouse(warehouse);
        stock.setChrtId(size.getChrtId());
        stock.setAmount(amount);
        stock.setSyncedAt(OffsetDateTime.parse("2026-03-29T08:00:00Z"));
        stockLevelRepository.save(stock);
    }
}
