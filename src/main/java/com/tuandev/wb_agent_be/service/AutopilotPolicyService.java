package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.admin.AdminAutopilotPolicyActionResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminAutopilotPolicyRiskResolutionResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminAutopilotPolicyStateResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneItemResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicyDomain;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicySource;
import com.tuandev.wb_agent_be.domain.entity.AutopilotTier;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AutopilotPolicyService {

    private static final Set<ActionType> EXECUTABLE_ACTIONS = EnumSet.of(
            ActionType.REFRESH_SYNC,
            ActionType.RUN_AI_ANALYSIS,
            ActionType.ACK_RECOMMENDATION,
            ActionType.CREATE_SELLER_TAG,
            ActionType.ASSIGN_SELLER_TAG_TO_CARD,
            ActionType.UPDATE_CARD_DESCRIPTION,
            ActionType.UPDATE_SELLER_TAG,
            ActionType.DELETE_SELLER_TAG
    );

    private static final Set<ActionType> HARD_AUTO_EXECUTION_CEILING = EnumSet.of(
            ActionType.REFRESH_SYNC,
            ActionType.RUN_AI_ANALYSIS,
            ActionType.ACK_RECOMMENDATION,
            ActionType.CREATE_SELLER_TAG,
            ActionType.DELETE_SELLER_TAG
    );

    private final ControlPlaneService controlPlaneService;

    @Transactional(readOnly = true)
    public AutopilotPolicyDecision resolve(ActionType actionType, ActionPlanRiskLevel riskLevel) {
        AutopilotPolicyDomain domain = domainFor(actionType);
        boolean featureEnabled = controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_AUTOPILOT_POLICY);
        boolean executable = EXECUTABLE_ACTIONS.contains(actionType);
        boolean domainEnabled = controlPlaneService.enabledAutopilotDomains().contains(domain);
        boolean withinAutoExecutionCeiling = HARD_AUTO_EXECUTION_CEILING.contains(actionType);

        if (!featureEnabled) {
            return decision(
                    executable ? AutopilotTier.APPROVAL_REQUIRED : AutopilotTier.MANUAL_ONLY,
                    domain,
                    AutopilotPolicySource.FEATURE_FLAG_DISABLED,
                    "Autopilot tier policy feature is disabled, so actions fall back to the safe non-auto path.",
                    domainEnabled,
                    withinAutoExecutionCeiling
            );
        }
        if (!executable) {
            return decision(
                    AutopilotTier.MANUAL_ONLY,
                    domain,
                    AutopilotPolicySource.BACKEND_EXECUTION_CAPABILITY,
                    "This action type is not executable in the backend and remains manual-only.",
                    domainEnabled,
                    withinAutoExecutionCeiling
            );
        }
        if (!domainEnabled) {
            return decision(
                    AutopilotTier.MANUAL_ONLY,
                    domain,
                    AutopilotPolicySource.DOMAIN_POLICY,
                    "This autopilot domain is disabled by admin policy.",
                    false,
                    withinAutoExecutionCeiling
            );
        }
        if (controlPlaneService.manualOnlyActions().contains(actionType)) {
            return decision(
                    AutopilotTier.MANUAL_ONLY,
                    domain,
                    AutopilotPolicySource.ACTION_TYPE_MANUAL_ONLY,
                    "This action type is forced to manual-only by admin policy.",
                    true,
                    withinAutoExecutionCeiling
            );
        }
        if (riskLevel != null && controlPlaneService.manualOnlyRiskLevels().contains(riskLevel)) {
            return decision(
                    AutopilotTier.MANUAL_ONLY,
                    domain,
                    AutopilotPolicySource.RISK_LEVEL_MANUAL_ONLY,
                    "This risk level is forced to manual-only by admin policy.",
                    true,
                    withinAutoExecutionCeiling
            );
        }
        if (riskLevel != null && controlPlaneService.approvalRequiredRiskLevels().contains(riskLevel)) {
            return decision(
                    AutopilotTier.APPROVAL_REQUIRED,
                    domain,
                    AutopilotPolicySource.RISK_LEVEL_APPROVAL_REQUIRED,
                    "This risk level requires seller approval by policy.",
                    true,
                    withinAutoExecutionCeiling
            );
        }
        if (controlPlaneService.requiresApproval(actionType)) {
            return decision(
                    AutopilotTier.APPROVAL_REQUIRED,
                    domain,
                    AutopilotPolicySource.ACTION_TYPE_APPROVAL_REQUIRED,
                    "This action type requires seller approval by policy.",
                    true,
                    withinAutoExecutionCeiling
            );
        }
        if (!withinAutoExecutionCeiling) {
            return decision(
                    AutopilotTier.APPROVAL_REQUIRED,
                    domain,
                    AutopilotPolicySource.BACKEND_AUTO_EXECUTION_CEILING,
                    "The backend safety ceiling does not allow this action type to auto-execute.",
                    true,
                    false
            );
        }
        if (controlPlaneService.autoExecuteActions().contains(actionType)) {
            return decision(
                    AutopilotTier.AUTO_EXECUTE,
                    domain,
                    AutopilotPolicySource.ACTION_TYPE_AUTO_EXECUTE,
                    "This low-risk action type is allowlisted for auto execution by admin policy within the backend safety ceiling.",
                    true,
                    true
            );
        }
        return decision(
                AutopilotTier.APPROVAL_REQUIRED,
                domain,
                AutopilotPolicySource.DEFAULT_APPROVAL_POLICY,
                "This action stays approval-required because it is executable but not auto-allowlisted.",
                true,
                withinAutoExecutionCeiling
        );
    }

    @Transactional(readOnly = true)
    public AdminAutopilotPolicyStateResponse describePolicyState() {
        List<AdminControlPlaneItemResponse> policyItems = controlPlaneService.listPolicyConfigs().items().stream()
                .filter(item -> item.configKey() == ControlPlaneConfigKey.AUTOPILOT_AUTO_EXECUTE_ACTIONS
                        || item.configKey() == ControlPlaneConfigKey.AUTOPILOT_APPROVAL_REQUIRED_ACTIONS
                        || item.configKey() == ControlPlaneConfigKey.AUTOPILOT_MANUAL_ONLY_ACTIONS
                        || item.configKey() == ControlPlaneConfigKey.AUTOPILOT_APPROVAL_REQUIRED_RISK_LEVELS
                        || item.configKey() == ControlPlaneConfigKey.AUTOPILOT_MANUAL_ONLY_RISK_LEVELS
                        || item.configKey() == ControlPlaneConfigKey.AUTOPILOT_ENABLED_DOMAINS)
                .toList();

        List<AdminAutopilotPolicyActionResponse> actionResolutions = Arrays.stream(ActionType.values())
                .map(actionType -> new AdminAutopilotPolicyActionResponse(
                        actionType,
                        domainFor(actionType).name(),
                        Arrays.stream(ActionPlanRiskLevel.values())
                                .map(riskLevel -> {
                                    AutopilotPolicyDecision decision = resolve(actionType, riskLevel);
                                    return new AdminAutopilotPolicyRiskResolutionResponse(
                                            riskLevel,
                                            decision.tier(),
                                            decision.executionMode(),
                                            decision.source().name(),
                                            decision.reason(),
                                            decision.domainEnabled(),
                                            decision.withinAutoExecutionCeiling()
                                    );
                                })
                                .toList()
                ))
                .toList();

        return new AdminAutopilotPolicyStateResponse(
                policyItems,
                List.copyOf(HARD_AUTO_EXECUTION_CEILING),
                List.copyOf(EXECUTABLE_ACTIONS),
                actionResolutions,
                OffsetDateTime.now().toString()
        );
    }

    public AutopilotPolicyDomain domainFor(ActionType actionType) {
        return switch (actionType) {
            case REFRESH_SYNC, RUN_AI_ANALYSIS -> AutopilotPolicyDomain.SAFE_SYNC_ANALYSIS;
            case ACK_RECOMMENDATION -> AutopilotPolicyDomain.SAFE_INTERNAL_RECOMPUTE;
            case CREATE_SELLER_TAG, ASSIGN_SELLER_TAG_TO_CARD, UPDATE_CARD_DESCRIPTION, UPDATE_SELLER_TAG, DELETE_SELLER_TAG -> AutopilotPolicyDomain.SAFE_WRITE_ACTIONS;
            case PREPARE_LISTING_UPDATE, PREPARE_ADS_STRATEGY, PREPARE_REPLY_DRAFT -> AutopilotPolicyDomain.MANUAL_PREPARATION;
        };
    }

    public Set<ActionType> hardAutoExecutionCeiling() {
        return EnumSet.copyOf(HARD_AUTO_EXECUTION_CEILING);
    }

    public Set<ActionType> executableActions() {
        return EnumSet.copyOf(EXECUTABLE_ACTIONS);
    }

    private AutopilotPolicyDecision decision(AutopilotTier tier,
                                             AutopilotPolicyDomain domain,
                                             AutopilotPolicySource source,
                                             String reason,
                                             boolean domainEnabled,
                                             boolean withinAutoExecutionCeiling) {
        return new AutopilotPolicyDecision(
                tier,
                switch (tier) {
                    case AUTO_EXECUTE -> ActionExecutionMode.AUTO_EXECUTABLE;
                    case APPROVAL_REQUIRED -> ActionExecutionMode.APPROVAL_REQUIRED;
                    case MANUAL_ONLY -> ActionExecutionMode.MANUAL_ONLY;
                },
                domain,
                source,
                reason,
                domainEnabled,
                withinAutoExecutionCeiling
        );
    }
}
