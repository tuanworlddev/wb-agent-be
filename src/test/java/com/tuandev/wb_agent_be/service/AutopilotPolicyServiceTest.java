package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneItemResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneListResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicyDomain;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicySource;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigGroup;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneScope;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneValueType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AutopilotPolicyServiceTest {

    @Mock
    private ControlPlaneService controlPlaneService;

    private AutopilotPolicyService service;

    @BeforeEach
    void setUp() {
        service = new AutopilotPolicyService(controlPlaneService);
        when(controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_AUTOPILOT_POLICY)).thenReturn(true);
        when(controlPlaneService.enabledAutopilotDomains()).thenReturn(EnumSet.allOf(AutopilotPolicyDomain.class));
        when(controlPlaneService.manualOnlyActions()).thenReturn(Set.of(ActionType.PREPARE_LISTING_UPDATE));
        when(controlPlaneService.manualOnlyRiskLevels()).thenReturn(Set.of(ActionPlanRiskLevel.CRITICAL));
        when(controlPlaneService.approvalRequiredRiskLevels()).thenReturn(Set.of(ActionPlanRiskLevel.MEDIUM, ActionPlanRiskLevel.HIGH));
        when(controlPlaneService.requiresApproval(any())).thenReturn(false);
        when(controlPlaneService.autoExecuteActions()).thenReturn(Set.of(ActionType.REFRESH_SYNC, ActionType.RUN_AI_ANALYSIS));
        when(controlPlaneService.listPolicyConfigs()).thenReturn(new AdminControlPlaneListResponse(List.of(
                item(ControlPlaneConfigKey.AUTOPILOT_AUTO_EXECUTE_ACTIONS),
                item(ControlPlaneConfigKey.AUTOPILOT_APPROVAL_REQUIRED_ACTIONS),
                item(ControlPlaneConfigKey.AUTOPILOT_MANUAL_ONLY_ACTIONS),
                item(ControlPlaneConfigKey.AUTOPILOT_APPROVAL_REQUIRED_RISK_LEVELS),
                item(ControlPlaneConfigKey.AUTOPILOT_MANUAL_ONLY_RISK_LEVELS),
                item(ControlPlaneConfigKey.AUTOPILOT_ENABLED_DOMAINS)
        ), "2026-03-31T00:00:00Z"));
    }

    @Test
    void resolve_lowRiskSafeActionCanAutoExecuteWhenAllowlisted() {
        AutopilotPolicyDecision decision = service.resolve(ActionType.REFRESH_SYNC, ActionPlanRiskLevel.LOW);

        assertEquals(ActionExecutionMode.AUTO_EXECUTABLE, decision.executionMode());
        assertEquals(AutopilotPolicySource.ACTION_TYPE_AUTO_EXECUTE, decision.source());
    }

    @Test
    void resolve_mediumRiskActionIsForcedToApprovalRequired() {
        AutopilotPolicyDecision decision = service.resolve(ActionType.RUN_AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM);

        assertEquals(ActionExecutionMode.APPROVAL_REQUIRED, decision.executionMode());
        assertEquals(AutopilotPolicySource.RISK_LEVEL_APPROVAL_REQUIRED, decision.source());
    }

    @Test
    void resolve_nonExecutableActionStaysManualOnly() {
        AutopilotPolicyDecision decision = service.resolve(ActionType.PREPARE_LISTING_UPDATE, ActionPlanRiskLevel.MEDIUM);

        assertEquals(ActionExecutionMode.MANUAL_ONLY, decision.executionMode());
        assertEquals(AutopilotPolicySource.BACKEND_EXECUTION_CAPABILITY, decision.source());
    }

    @Test
    void resolve_disabledDomainForcesManualOnly() {
        when(controlPlaneService.enabledAutopilotDomains()).thenReturn(Set.of(AutopilotPolicyDomain.SAFE_SYNC_ANALYSIS));

        AutopilotPolicyDecision decision = service.resolve(ActionType.ACK_RECOMMENDATION, ActionPlanRiskLevel.LOW);

        assertEquals(ActionExecutionMode.MANUAL_ONLY, decision.executionMode());
        assertEquals(AutopilotPolicySource.DOMAIN_POLICY, decision.source());
        assertFalse(decision.domainEnabled());
    }

    @Test
    void resolve_newCommercialSafeWriteStillRequiresApprovalOutsideHardAutoCeiling() {
        AutopilotPolicyDecision decision = service.resolve(ActionType.UPDATE_CARD_DESCRIPTION, ActionPlanRiskLevel.MEDIUM);

        assertEquals(ActionExecutionMode.APPROVAL_REQUIRED, decision.executionMode());
        assertEquals(AutopilotPolicySource.RISK_LEVEL_APPROVAL_REQUIRED, decision.source());
    }

    @Test
    void describePolicyStateReturnsMatrixForAdminInspection() {
        assertEquals(11, service.describePolicyState().actionResolutions().size());
    }

    private AdminControlPlaneItemResponse item(ControlPlaneConfigKey key) {
        return new AdminControlPlaneItemResponse(
                1L,
                ControlPlaneConfigGroup.ACTION_POLICY,
                key,
                ControlPlaneValueType.STRING_LIST,
                ControlPlaneScope.GLOBAL,
                true,
                List.of(),
                key.description(),
                true,
                false,
                99L,
                "2026-03-31T00:00:00Z"
        );
    }
}
