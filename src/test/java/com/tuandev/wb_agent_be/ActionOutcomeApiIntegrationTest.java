package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeReevaluationStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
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
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ActionOutcomeApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private WbShopRepository shopRepository;
    @Autowired
    private WbActionPlanRepository actionPlanRepository;
    @Autowired
    private WbActionOutcomeRepository actionOutcomeRepository;
    @Autowired
    private JwtUtils jwtUtils;

    private String jwt;
    private Long shopId;
    private Long successOutcomeId;

    @BeforeEach
    void setUp() {
        actionOutcomeRepository.deleteAll();
        actionPlanRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("action-outcome-owner@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Outcome API Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        WbActionPlanEntity refreshPlan = actionPlanRepository.save(actionPlan(shop, ActionType.REFRESH_SYNC, 1L));
        WbActionPlanEntity ackPlan = actionPlanRepository.save(actionPlan(shop, ActionType.ACK_RECOMMENDATION, 2L));

        successOutcomeId = actionOutcomeRepository.save(outcome(shop, refreshPlan, ActionType.REFRESH_SYNC, ActionOutcomeEvaluationResult.SUCCESS, "Refresh worked", OffsetDateTime.parse("2026-03-30T03:01:00Z"))).getId();
        actionOutcomeRepository.save(outcome(shop, ackPlan, ActionType.ACK_RECOMMENDATION, ActionOutcomeEvaluationResult.NO_EFFECT, "No status change", OffsetDateTime.parse("2026-03-29T03:01:00Z")));
    }

    @Test
    void listAndDetailOutcomes_supportFilteringAndPagination() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/action-outcomes", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("actionPlanId", String.valueOf(actionOutcomeRepository.findById(successOutcomeId).orElseThrow().getActionPlan().getId()))
                        .param("actionType", ActionType.REFRESH_SYNC.name())
                        .param("evaluationResult", ActionOutcomeEvaluationResult.SUCCESS.name())
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id", is(successOutcomeId.intValue())))
                .andExpect(jsonPath("$.items[0].evaluation_result", is("SUCCESS")))
                .andExpect(jsonPath("$.items[0].reevaluation_status", is("COMPLETED")))
                .andExpect(jsonPath("$.items[0].reevaluation_result", is("SUCCESS")));

        mockMvc.perform(get("/api/shops/{shopId}/action-outcomes/{outcomeId}", shopId, successOutcomeId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(successOutcomeId.intValue())))
                .andExpect(jsonPath("$.action_type", is("REFRESH_SYNC")))
                .andExpect(jsonPath("$.evaluation_reason", is("Refresh worked")))
                .andExpect(jsonPath("$.reevaluation_status", is("COMPLETED")))
                .andExpect(jsonPath("$.reevaluation_reason", is("Delayed refresh proof")));
    }

    private WbActionPlanEntity actionPlan(WbShopEntity shop, ActionType actionType, Long idSeed) {
        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(ActionPlanSourceType.OPERATOR);
        actionPlan.setIntent(ActionPlanIntent.SYNC_OPERATIONS);
        actionPlan.setActionType(actionType);
        actionPlan.setTargetType(ActionTargetType.SHOP);
        actionPlan.setTargetId(shop.getShopId());
        actionPlan.setTitle("Action " + idSeed);
        actionPlan.setReasonSummary("Reason " + idSeed);
        actionPlan.setProposedPayload(Map.of("scope", "dashboard"));
        actionPlan.setRiskLevel(ActionPlanRiskLevel.LOW);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);
        actionPlan.setCreatedAt(OffsetDateTime.parse("2026-03-30T03:00:00Z"));
        actionPlan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T03:00:00Z"));
        actionPlan.setApprovedAt(OffsetDateTime.parse("2026-03-30T03:00:00Z"));
        actionPlan.setExecutedAt(OffsetDateTime.parse("2026-03-30T03:01:00Z"));
        return actionPlan;
    }

    private WbActionOutcomeEntity outcome(WbShopEntity shop,
                                          WbActionPlanEntity actionPlan,
                                          ActionType actionType,
                                          ActionOutcomeEvaluationResult evaluationResult,
                                          String reason,
                                          OffsetDateTime createdAt) {
        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setShop(shop);
        outcome.setActionPlan(actionPlan);
        outcome.setActionType(actionType);
        outcome.setBeforeMetrics(Map.of("sync", Map.of("staleDomains", java.util.List.of("analytics"))));
        outcome.setAfterMetrics(Map.of("sync", Map.of("staleDomains", java.util.List.of())));
        outcome.setDeltaMetrics(Map.of("beforeStaleDomains", java.util.List.of("analytics"), "afterStaleDomains", java.util.List.of()));
        outcome.setEvaluationResult(evaluationResult);
        outcome.setEvaluationReason(reason);
        outcome.setMeasuredFrom(createdAt.minusMinutes(1));
        outcome.setMeasuredTo(createdAt);
        outcome.setEvaluatedAt(createdAt);
        outcome.setReevaluationDueAt(createdAt.plusHours(2));
        outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.COMPLETED);
        outcome.setReevaluationAttemptedAt(createdAt.plusHours(2));
        outcome.setReevaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
        outcome.setReevaluationReason("Delayed refresh proof");
        outcome.setReevaluationMetrics(Map.of("sync", Map.of("staleDomains", java.util.List.of())));
        outcome.setReevaluationDeltaMetrics(Map.of("beforeStaleDomains", java.util.List.of("analytics"), "afterStaleDomains", java.util.List.of()));
        outcome.setCreatedAt(createdAt);
        return outcome;
    }
}
