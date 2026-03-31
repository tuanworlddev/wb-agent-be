package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.integration.ai.client.GeminiAiClient;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.ShopSyncStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LiveAdminControlPlaneVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveAdminControlPlaneVerificationTest.class);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private WbShopRepository shopRepository;
    @Autowired
    private WbSyncStateRepository syncStateRepository;
    @Autowired
    private WbControlPlaneConfigRepository configRepository;
    @Autowired
    private ShopSyncStateService shopSyncStateService;
    @Autowired
    private GeminiAiClient geminiAiClient;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private ObjectMapper objectMapper;

    private String adminJwt;
    private String sellerJwt;
    private Long shopId;

    @BeforeEach
    void setUp() {
        configRepository.deleteAll();
        syncStateRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity admin = userRepository.save(WbUserEntity.builder()
                .email("live-admin@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                .email("live-seller@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());
        sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(seller)
                .name("Control Plane Runtime Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();
    }

    @Test
    void adminChangeUpdatesRuntimePathsAndSellerStaysBlocked() throws Exception {
        update(ControlPlaneConfigKey.SYNC_CARDS_STALE_AFTER, "PT5M");
        update(ControlPlaneConfigKey.ACTIVE_AI_MODEL, "gemini-2.5-pro");

        WbSyncStateEntity state = new WbSyncStateEntity();
        state.setShopId(shopId);
        state.setSyncName(SyncType.CARDS.syncName());
        state.setStatus(SyncStatus.COMPLETED);
        state.setLastSuccessfulSyncAt(OffsetDateTime.now().minusMinutes(10));
        state.setLastAttemptAt(OffsetDateTime.now().minusMinutes(10));
        syncStateRepository.save(state);

        boolean stale = shopSyncStateService.isStaleOrNeverSynced(SyncType.CARDS, state, OffsetDateTime.now());
        assertTrue(stale);
        assertEquals(Duration.ofMinutes(5), shopSyncStateService.staleAfter(SyncType.CARDS));
        assertEquals("gemini-2.5-pro", geminiAiClient.modelName());

        mockMvc.perform(get("/api/admin/control-plane/configs")
                        .header("Authorization", "Bearer " + sellerJwt))
                .andExpect(status().isForbidden());

        log.info("LIVE_ADMIN_CONTROL_PLANE_EVIDENCE shopId={} cardsStaleAfter={} aiModel={} sellerBlocked=true configRows={}",
                shopId,
                shopSyncStateService.staleAfter(SyncType.CARDS),
                geminiAiClient.modelName(),
                configRepository.count());
    }

    private void update(ControlPlaneConfigKey key, String value) throws Exception {
        String response = mockMvc.perform(put("/api/admin/control-plane/configs/{key}", key)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", value, "enabled", true))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode json = objectMapper.readTree(response);
        assertEquals(key.name(), json.get("config_key").asText());
    }
}
