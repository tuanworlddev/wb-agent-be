package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.MonitoringStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbMonitoringStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbMonitoringStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MonitoringStatusApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private WbShopRepository shopRepository;
    @Autowired
    private WbMonitoringStateRepository monitoringStateRepository;
    @Autowired
    private WbSyncStateRepository syncStateRepository;
    @Autowired
    private JwtUtils jwtUtils;

    private Long shopId;
    private String jwt;

    @BeforeEach
    void setUp() {
        syncStateRepository.deleteAll();
        monitoringStateRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("monitoring@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Monitoring Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        WbMonitoringStateEntity monitoringState = new WbMonitoringStateEntity();
        monitoringState.setShopId(shopId);
        monitoringState.setStatus(MonitoringStatus.IDLE);
        monitoringState.setLastMonitoredAt(OffsetDateTime.parse("2026-03-30T03:00:00Z"));
        monitoringState.setNextExpectedRunAt(OffsetDateTime.parse("2026-03-30T03:05:00Z"));
        monitoringState.setCooldownUntil(OffsetDateTime.parse("2026-03-30T03:30:00Z"));
        monitoringState.setLastSignalHash("abc123");
        monitoringState.setLatestSummary(Map.of("criticalInventoryCount", 2, "openRecommendationCount", 4));
        monitoringState.setLatestDetectedSignalChanges(List.of(Map.of("type", "inventory", "summary", "Critical inventory risk increased")));
        monitoringState.setLatestTriggeredActions(List.of(Map.of("kind", "refresh_sync", "actionType", "REFRESH_SYNC", "status", "EXECUTED")));
        monitoringState.setUpdatedAt(OffsetDateTime.parse("2026-03-30T03:00:00Z"));
        monitoringStateRepository.save(monitoringState);

        syncStateRepository.save(syncState("cards", SyncStatus.COMPLETED, false, false, shopId));
        syncStateRepository.save(syncState("stocks", SyncStatus.FAILED, true, false, shopId));
        syncStateRepository.save(syncState("analytics", SyncStatus.COMPLETED, false, false, shopId));
    }

    @Test
    void monitoringStatus_returnsShopScopedCurrentState() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/monitoring-status", shopId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shopId").value(shopId))
                .andExpect(jsonPath("$.status").value("IDLE"))
                .andExpect(jsonPath("$.lastMonitoredAt").value("2026-03-30T03:00Z"))
                .andExpect(jsonPath("$.nextExpectedRunAt").value("2026-03-30T03:05Z"))
                .andExpect(jsonPath("$.cooldownUntil").value("2026-03-30T03:30Z"))
                .andExpect(jsonPath("$.staleDomains", hasItem("inventory")))
                .andExpect(jsonPath("$.latestDetectedSignalChanges[0].type").value("inventory"))
                .andExpect(jsonPath("$.lastTriggeredActions[0].actionType").value("REFRESH_SYNC"))
                .andExpect(jsonPath("$.syncOverview.inventory.status").value("FAILED"));
    }

    private WbSyncStateEntity syncState(String syncName, SyncStatus status, boolean stale, boolean neverSynced, Long shopId) {
        WbSyncStateEntity state = new WbSyncStateEntity();
        state.setShopId(shopId);
        state.setSyncName(syncName);
        state.setStatus(status);
        state.setLastAttemptAt(OffsetDateTime.parse("2026-03-30T02:55:00Z"));
        state.setLastSuccessfulSyncAt(neverSynced ? null : OffsetDateTime.parse("2026-03-30T02:50:00Z"));
        state.setNextScheduledAt(OffsetDateTime.parse("2026-03-30T03:10:00Z"));
        state.setStaleAfterAt(stale ? OffsetDateTime.parse("2026-03-30T02:59:00Z") : OffsetDateTime.parse("2026-03-31T03:20:00Z"));
        state.setFailureCount(status == SyncStatus.FAILED ? 1 : 0);
        return state;
    }
}
