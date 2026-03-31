package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockSnapshotItemEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockSnapshotItemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
class WbStockRepositoryConstraintTest {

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
    private WbStockSnapshotItemRepository stockSnapshotItemRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Test
    void duplicateCurrentStockForSameWarehouseAndSize_violatesUniqueConstraint() {
        Fixture fixture = createFixture("stock-a@test.com");

        stockLevelRepository.saveAndFlush(stockLevel(fixture, 3));
        assertThrows(Exception.class, () -> stockLevelRepository.saveAndFlush(stockLevel(fixture, 7)));
    }

    @Test
    void duplicateSnapshotItemWithinSameRun_violatesUniqueConstraint() {
        Fixture fixture = createFixture("stock-b@test.com");

        stockSnapshotItemRepository.saveAndFlush(snapshotItem(fixture, 2));
        assertThrows(Exception.class, () -> stockSnapshotItemRepository.saveAndFlush(snapshotItem(fixture, 4)));
    }

    private Fixture createFixture(String email) {
        WbUserEntity user = userRepository.saveAndFlush(WbUserEntity.builder()
                .email(email)
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        WbShopEntity shop = shopRepository.saveAndFlush(WbShopEntity.builder()
                .user(user)
                .name("Stock Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(1001L);
        card.setImtId(2001L);
        card.setTitle("Stock Card");
        card.setIsActive(true);

        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setChrtId(5001L);
        size.setTechSize("M");
        size.setWbSize("46");
        size.setSkus(List.of("sku"));
        card.addSize(size);

        card = cardRepository.saveAndFlush(card);
        size = card.getSizes().getFirst();

        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setWbWarehouseId(15L);
        warehouse.setName("Main");
        warehouse.setIsActive(true);
        warehouse.setSyncedAt(OffsetDateTime.now());
        warehouse = warehouseRepository.saveAndFlush(warehouse);

        WbSyncLogEntity syncLog = new WbSyncLogEntity();
        syncLog.setShop(shop);
        syncLog.setSyncName("stocks");
        syncLog.setStartedAt(OffsetDateTime.now());
        syncLog.setStatus(SyncStatus.IN_PROGRESS);
        syncLog = syncLogRepository.saveAndFlush(syncLog);

        return new Fixture(shop, card, size, warehouse, syncLog);
    }

    private WbStockLevelEntity stockLevel(Fixture fixture, int amount) {
        WbStockLevelEntity level = new WbStockLevelEntity();
        level.setShop(fixture.shop());
        level.setWarehouse(fixture.warehouse());
        level.setCard(fixture.card());
        level.setCardSize(fixture.size());
        level.setChrtId(fixture.size().getChrtId());
        level.setAmount(amount);
        level.setSyncedAt(OffsetDateTime.now());
        return level;
    }

    private WbStockSnapshotItemEntity snapshotItem(Fixture fixture, int amount) {
        WbStockSnapshotItemEntity item = new WbStockSnapshotItemEntity();
        item.setSyncLog(fixture.syncLog());
        item.setShop(fixture.shop());
        item.setWarehouse(fixture.warehouse());
        item.setCardId(fixture.card().getId());
        item.setCardSizeId(fixture.size().getId());
        item.setNmId(fixture.card().getNmId());
        item.setChrtId(fixture.size().getChrtId());
        item.setAmount(amount);
        item.setCapturedAt(OffsetDateTime.now());
        return item;
    }

    private record Fixture(
            WbShopEntity shop,
            WbCardEntity card,
            WbCardSizeEntity size,
            WbWarehouseEntity warehouse,
            WbSyncLogEntity syncLog
    ) {
    }
}
