package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneAuditLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminControlPlaneApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private WbControlPlaneConfigRepository configRepository;
    @Autowired
    private WbControlPlaneAuditLogRepository auditLogRepository;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private ObjectMapper objectMapper;

    private String adminJwt;
    private String sellerJwt;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        configRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity admin = userRepository.save(WbUserEntity.builder()
                .email("admin@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                .email("seller@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());
        sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());
    }

    @Test
    void adminCanReadAndUpdateConfigsWhileSellerIsForbidden() throws Exception {
        mockMvc.perform(get("/api/admin/control-plane/configs")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items[0].config_group").exists());

        mockMvc.perform(put("/api/admin/control-plane/configs/{key}", ControlPlaneConfigKey.ACTIVE_AI_MODEL)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", "gemini-2.5-pro", "enabled", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.config_key", is("ACTIVE_AI_MODEL")))
                .andExpect(jsonPath("$.value", is("gemini-2.5-pro")))
                .andExpect(jsonPath("$.updated_by").isNumber());

        mockMvc.perform(get("/api/admin/control-plane/policies")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()", greaterThanOrEqualTo(8)));

        mockMvc.perform(get("/api/admin/control-plane/autopilot-policy")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hard_auto_execution_ceiling").isArray())
                .andExpect(jsonPath("$.action_resolutions").isArray())
                .andExpect(jsonPath("$.action_resolutions[0].risk_resolutions").isArray());

        mockMvc.perform(get("/api/admin/control-plane/feature-flags")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());

        mockMvc.perform(get("/api/admin/control-plane/configs")
                        .header("Authorization", "Bearer " + sellerJwt))
                .andExpect(status().isForbidden());

        assertEquals(1L, configRepository.count());
        assertEquals(1L, auditLogRepository.count());
    }
}
