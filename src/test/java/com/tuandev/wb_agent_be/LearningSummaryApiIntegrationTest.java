package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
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
import com.tuandev.wb_agent_be.domain.entity.WbLearningSummaryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbLearningSummaryRepository;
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
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LearningSummaryApiIntegrationTest {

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
    private WbLearningSummaryRepository learningSummaryRepository;
    @Autowired
    private JwtUtils jwtUtils;

    private String jwt;
    private Long shopId;

    @BeforeEach
    void setUp() {
        learningSummaryRepository.deleteAll();
        actionOutcomeRepository.deleteAll();
        actionPlanRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("learning-api@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Learning API Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        actionOutcomeRepository.save(outcome(plan(shop, ActionType.REFRESH_SYNC, ActionPlanIntent.SYNC_OPERATIONS, ActionPlanRiskLevel.LOW, 1L),
                ActionType.REFRESH_SYNC, ActionOutcomeEvaluationResult.SUCCESS, Map.of("deltaOpenCount", 10), "2026-03-30T01:00:00Z"));
        actionOutcomeRepository.save(outcome(plan(shop, ActionType.REFRESH_SYNC, ActionPlanIntent.SYNC_OPERATIONS, ActionPlanRiskLevel.LOW, 2L),
                ActionType.REFRESH_SYNC, ActionOutcomeEvaluationResult.NEGATIVE, Map.of("deltaOpenCount", -2), "2026-03-30T02:00:00Z"));
        actionOutcomeRepository.save(outcome(plan(shop, ActionType.ACK_RECOMMENDATION, ActionPlanIntent.RECOMMENDATION_MANAGEMENT, ActionPlanRiskLevel.MEDIUM, 3L),
                ActionType.ACK_RECOMMENDATION, ActionOutcomeEvaluationResult.NO_EFFECT, Map.of(), "2026-03-30T03:00:00Z"));
    }

    @Test
    void listLearningSummary_refreshesAndFiltersByScope() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/learning-summary", shopId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shop_id", is(shopId.intValue())))
                .andExpect(jsonPath("$.items", hasSize(6)))
                .andExpect(jsonPath("$.items[0].learning_scope_type").exists())
                .andExpect(jsonPath("$.refreshed_at").exists());

        mockMvc.perform(get("/api/shops/{shopId}/learning-summary/ACTION_TYPE", shopId)
                        .param("scopeKey", "REFRESH_SYNC")
                        .param("minSuccessRate", "0.5")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].learning_scope_key", is("REFRESH_SYNC")))
                .andExpect(jsonPath("$.items[0].success_count", is(1)))
                .andExpect(jsonPath("$.items[0].negative_count", is(1)))
                .andExpect(jsonPath("$.items[0].success_rate", closeTo(0.5D, 0.0001D)))
                .andExpect(jsonPath("$.items[0].avg_delta_summary.avgDeltaOpenCount", closeTo(4.0D, 0.0001D)));

        assertEquals(6L, learningSummaryRepository.countByShop_ShopId(shopId));
    }

    private WbActionPlanEntity plan(WbShopEntity shop,
                                    ActionType actionType,
                                    ActionPlanIntent intent,
                                    ActionPlanRiskLevel riskLevel,
                                    Long targetId) {
        WbActionPlanEntity plan = new WbActionPlanEntity();
        plan.setShop(shop);
        plan.setSourceType(ActionPlanSourceType.SYSTEM);
        plan.setIntent(intent);
        plan.setActionType(actionType);
        plan.setTargetType(ActionTargetType.SHOP);
        plan.setTargetId(targetId);
        plan.setTitle(actionType.name());
        plan.setReasonSummary("reason");
        plan.setProposedPayload(Map.of());
        plan.setRiskLevel(riskLevel);
        plan.setStatus(ActionPlanStatus.EXECUTED);
        plan.setCreatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        plan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        plan.setApprovedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        plan.setExecutedAt(OffsetDateTime.parse("2026-03-30T00:00:30Z"));
        return actionPlanRepository.save(plan);
    }

    private WbActionOutcomeEntity outcome(WbActionPlanEntity plan,
                                          ActionType actionType,
                                          ActionOutcomeEvaluationResult result,
                                          Map<String, Object> deltaMetrics,
                                          String timestamp) {
        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setActionPlan(plan);
        outcome.setShop(plan.getShop());
        outcome.setActionType(actionType);
        outcome.setBeforeMetrics(Map.of());
        outcome.setAfterMetrics(Map.of());
        outcome.setDeltaMetrics(deltaMetrics);
        outcome.setEvaluationResult(result);
        outcome.setEvaluationReason("reason");
        outcome.setMeasuredFrom(OffsetDateTime.parse(timestamp));
        outcome.setMeasuredTo(OffsetDateTime.parse(timestamp));
        outcome.setEvaluatedAt(OffsetDateTime.parse(timestamp));
        outcome.setCreatedAt(OffsetDateTime.parse(timestamp));
        return outcome;
    }
}
