package com.tuandev.wb_agent_be.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneItemResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneUpdateRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicyDomain;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigGroup;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneAuditLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class ControlPlaneServiceTest {

    @Autowired
    private ControlPlaneService controlPlaneService;
    @Autowired
    private WbControlPlaneConfigRepository configRepository;
    @Autowired
    private WbControlPlaneAuditLogRepository auditLogRepository;
    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        auditLogRepository.deleteAll();
        configRepository.deleteAll();
    }

    @Test
    void upsert_storesTypedDurationAndAudit() throws Exception {
        AdminControlPlaneItemResponse response = controlPlaneService.updateConfig(
                77L,
                ControlPlaneConfigKey.MONITORING_COOLDOWN,
                new AdminControlPlaneUpdateRequest(objectMapper.readTree("\"PT7M\""), true)
        );

        assertEquals(ControlPlaneConfigGroup.MONITORING, response.configGroup());
        assertEquals("PT7M", response.value());
        assertEquals(77L, response.updatedBy());
        assertEquals(Duration.ofMinutes(7), controlPlaneService.monitoringCooldown(Duration.ofMinutes(30)));
        assertEquals(1L, configRepository.count());
        assertEquals(1L, auditLogRepository.count());
    }

    @Test
    void autoExecuteActions_filtersToPlatformSafeCeiling() throws Exception {
        controlPlaneService.updatePolicy(
                88L,
                ControlPlaneConfigKey.AUTOPILOT_AUTO_EXECUTE_ACTIONS,
                new AdminControlPlaneUpdateRequest(objectMapper.readTree("[\"REFRESH_SYNC\",\"RUN_AI_ANALYSIS\",\"CREATE_SELLER_TAG\"]"), true)
        );

        Set<ActionType> result = controlPlaneService.autoExecuteActions();

        assertTrue(result.contains(ActionType.REFRESH_SYNC));
        assertTrue(result.contains(ActionType.RUN_AI_ANALYSIS));
        assertTrue(result.contains(ActionType.CREATE_SELLER_TAG));
        assertEquals(3, result.size());
    }

    @Test
    void autopilotPolicyListsReadTypedEnums() throws Exception {
        controlPlaneService.updatePolicy(
                88L,
                ControlPlaneConfigKey.AUTOPILOT_APPROVAL_REQUIRED_RISK_LEVELS,
                new AdminControlPlaneUpdateRequest(objectMapper.readTree("[\"MEDIUM\",\"HIGH\"]"), true)
        );
        controlPlaneService.updatePolicy(
                88L,
                ControlPlaneConfigKey.AUTOPILOT_ENABLED_DOMAINS,
                new AdminControlPlaneUpdateRequest(objectMapper.readTree("[\"SAFE_SYNC_ANALYSIS\",\"SAFE_WRITE_ACTIONS\"]"), true)
        );

        assertEquals(Set.of(ActionPlanRiskLevel.MEDIUM, ActionPlanRiskLevel.HIGH), controlPlaneService.approvalRequiredRiskLevels());
        assertEquals(Set.of(AutopilotPolicyDomain.SAFE_SYNC_ANALYSIS, AutopilotPolicyDomain.SAFE_WRITE_ACTIONS), controlPlaneService.enabledAutopilotDomains());
    }
}
