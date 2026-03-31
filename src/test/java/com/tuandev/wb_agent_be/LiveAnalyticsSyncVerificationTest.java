package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_analytics_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_analytics_verification",
        "spring.flyway.schemas=live_analytics_verification",
        "spring.flyway.create-schemas=true",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveAnalyticsSyncVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveAnalyticsSyncVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_analytics_verification";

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
    private AnalyticsSyncService analyticsSyncService;

    @Autowired
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Autowired
    private WbAnalyticsProductHistoryRepository historyRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

    @Test
    void verifyLiveWildberriesAnalyticsSync() {
        String token = liveToken();
        Assumptions.assumeTrue(token != null && !token.isBlank(), "WB live analytics token is required");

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
                .email("live-analytics-proof-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest request = new ShopRequest();
            request.setName("Live Analytics Verification Shop " + UUID.randomUUID());
            request.setWbApiKey(token);
            shopId = shopService.createShop(user.getUserId(), request).getShopId();

            analyticsSyncService.syncAnalytics(user.getUserId(), shopId, 5, 30, true);

            List<WbAnalyticsProductSnapshotEntity> snapshots = snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
            List<WbAnalyticsProductHistoryEntity> historyRows = historyRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(shopId);
            WbSyncLogEntity logEntry = syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, "analytics").orElseThrow();
            WbSyncStateEntity state = syncStateRepository.findByShopIdAndSyncName(shopId, "analytics").orElseThrow();

            assertFalse(snapshots.isEmpty(), "Expected analytics snapshot rows from live sync");
            assertFalse(historyRows.isEmpty(), "Expected analytics history rows from live sync");
            assertEquals(
                    snapshots.size(),
                    snapshots.stream()
                            .map(snapshot -> snapshot.getNmId()
                                    + ":" + snapshot.getSelectedStartDate()
                                    + ":" + snapshot.getSelectedEndDate()
                                    + ":" + snapshot.getPastStartDate()
                                    + ":" + snapshot.getPastEndDate())
                            .collect(Collectors.toSet())
                            .size()
            );
            assertEquals(
                    historyRows.size(),
                    historyRows.stream()
                            .map(row -> row.getNmId() + ":" + row.getAggregationLevel() + ":" + row.getBucketDate())
                            .collect(Collectors.toSet())
                            .size()
            );
            assertEquals(SyncStatus.COMPLETED, logEntry.getStatus());
            assertEquals(SyncStatus.COMPLETED, state.getStatus());
            assertNotNull(state.getLastSuccessfulSyncAt());

            WbAnalyticsProductSnapshotEntity firstSnapshot = snapshots.getFirst();
            WbAnalyticsProductHistoryEntity firstHistory = historyRows.getFirst();
            log.info("LIVE_ANALYTICS_REQUEST scope=onePage limit=5 periodDays=30 shopId={}", shopId);
            log.info("LIVE_ANALYTICS_EVIDENCE snapshots={} historyRows={} processed={} status={} currency={} firstNmId={}",
                    snapshots.size(),
                    historyRows.size(),
                    logEntry.getRecordsProcessed(),
                    logEntry.getStatus(),
                    firstSnapshot.getCurrency(),
                    firstSnapshot.getNmId());
            log.info("LIVE_ANALYTICS_STATE lastSuccess={} offset={} windowStart={} windowEnd={} firstHistoryDate={}",
                    state.getLastSuccessfulSyncAt(),
                    state.getCursorOffset(),
                    state.getWindowStartDate(),
                    state.getWindowEndDate(),
                    firstHistory.getBucketDate());
        } finally {
            if (shopId != null) {
                historyRepository.deleteAll();
                snapshotRepository.deleteAll();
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
        String explicit = System.getenv("WB_LIVE_ANALYTICS_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        explicit = System.getenv("WB_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("WB_API_KEY");
    }
}
