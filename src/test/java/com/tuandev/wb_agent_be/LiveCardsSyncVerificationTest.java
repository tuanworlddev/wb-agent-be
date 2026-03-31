package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_sync_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_sync_verification",
        "spring.flyway.schemas=live_sync_verification",
        "spring.flyway.create-schemas=true",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.timeout=30s"
})
@EnabledIfEnvironmentVariable(named = "WB_LIVE_API_KEY", matches = ".+")
class LiveCardsSyncVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveCardsSyncVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_sync_verification";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbShopCredentialsRepository credentialsRepository;

    @Autowired
    private ShopService shopService;

    @Autowired
    private CardsSyncService cardsSyncService;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbCardSizeRepository cardSizeRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

    @Test
    void verifyLiveWildberriesSyncAndIdempotency() {
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        flyway.clean();
        flyway.migrate();

        String token = System.getenv("WB_LIVE_API_KEY");
        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-proof-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest request = new ShopRequest();
            request.setName("Live Verification Shop " + UUID.randomUUID());
            request.setWbApiKey(token);
            shopId = shopService.createShop(user.getUserId(), request).getShopId();

            cardsSyncService.syncCards(user.getUserId(), shopId, 10, true);

            List<WbCardEntity> firstCards = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
            List<WbCardSizeEntity> firstSizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId);
            Set<Long> firstCardIds = firstCards.stream().map(WbCardEntity::getId).collect(Collectors.toSet());
            Set<Long> firstSizeIds = firstSizes.stream().map(WbCardSizeEntity::getId).collect(Collectors.toSet());

            WbSyncLogEntity firstLog = syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, "cards").orElseThrow();
            WbSyncStateEntity firstState = syncStateRepository.findByShopIdAndSyncName(shopId, "cards").orElseThrow();
            Long firstCursorNmId = firstState.getCursorNmId();

            firstState.setCursorUpdatedAt(null);
            firstState.setCursorNmId(null);
            syncStateRepository.save(firstState);

            cardsSyncService.syncCards(user.getUserId(), shopId, 10, true);

            List<WbCardEntity> secondCards = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
            List<WbCardSizeEntity> secondSizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId);
            WbSyncLogEntity secondLog = syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, "cards").orElseThrow();
            WbSyncStateEntity secondState = syncStateRepository.findByShopIdAndSyncName(shopId, "cards").orElseThrow();

            assertFalse(secondCards.isEmpty());
            assertEquals(firstCards.size(), secondCards.size());
            assertEquals(firstSizes.size(), secondSizes.size());
            assertEquals(firstCards.size(), secondCards.stream().map(WbCardEntity::getNmId).collect(Collectors.toSet()).size());
            assertEquals(firstCardIds, secondCards.stream().map(WbCardEntity::getId).collect(Collectors.toSet()));
            assertEquals(firstSizeIds, secondSizes.stream().map(WbCardSizeEntity::getId).collect(Collectors.toSet()));
            assertEquals(
                    secondSizes.size(),
                    secondSizes.stream()
                            .map(size -> size.getCard().getId() + ":" + size.getChrtId())
                            .collect(Collectors.toSet())
                            .size()
            );
            assertEquals(SyncStatus.COMPLETED, secondLog.getStatus());
            assertEquals(SyncStatus.COMPLETED, secondState.getStatus());
            assertNotNull(secondState.getCursorNmId());
            assertEquals(firstCursorNmId, secondState.getCursorNmId());

            log.info("LIVE_SYNC_REQUEST scope=onePage limit=10 shopId={}", shopId);
            log.info("LIVE_SYNC_EVIDENCE firstRun cards={} sizes={} processed={} status={}",
                    firstCards.size(), firstSizes.size(), firstLog.getRecordsProcessed(), firstLog.getStatus());
            log.info("LIVE_SYNC_EVIDENCE secondRun cards={} sizes={} processed={} status={}",
                    secondCards.size(), secondSizes.size(), secondLog.getRecordsProcessed(), secondLog.getStatus());
            log.info("LIVE_SYNC_STATE cursorNmId={} cursorUpdatedAt={} lastSuccess={}",
                    secondState.getCursorNmId(), secondState.getCursorUpdatedAt(), secondState.getLastSuccessfulSyncAt());
        } finally {
            if (shopId != null) {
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
}
