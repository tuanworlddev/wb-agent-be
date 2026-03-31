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
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class WbActionOutcomeRepositoryTest {

    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private WbShopRepository shopRepository;
    @Autowired
    private WbActionPlanRepository actionPlanRepository;
    @Autowired
    private WbActionOutcomeRepository actionOutcomeRepository;

    private WbShopEntity shop;
    private WbActionPlanEntity actionPlan;

    @BeforeEach
    void setUp() {
        actionOutcomeRepository.deleteAll();
        actionPlanRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("repo-action-outcome@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Outcome Repo Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(ActionPlanSourceType.OPERATOR);
        actionPlan.setIntent(ActionPlanIntent.SYNC_OPERATIONS);
        actionPlan.setActionType(ActionType.REFRESH_SYNC);
        actionPlan.setTargetType(ActionTargetType.SHOP);
        actionPlan.setTargetId(shop.getShopId());
        actionPlan.setTitle("Refresh dashboard");
        actionPlan.setReasonSummary("Refresh stale sync state");
        actionPlan.setProposedPayload(Map.of("scope", "dashboard"));
        actionPlan.setRiskLevel(ActionPlanRiskLevel.LOW);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);
        actionPlan.setCreatedAt(OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        actionPlan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        actionPlan.setApprovedAt(OffsetDateTime.parse("2026-03-30T02:00:30Z"));
        actionPlan.setExecutedAt(OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        actionPlan = actionPlanRepository.save(actionPlan);
    }

    @Test
    void outcomeJsonAndShopScope_arePersisted() {
        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setActionPlan(actionPlan);
        outcome.setShop(shop);
        outcome.setNmId(null);
        outcome.setActionType(ActionType.REFRESH_SYNC);
        outcome.setBeforeMetrics(Map.of("sync", Map.of("staleDomains", java.util.List.of("analytics"))));
        outcome.setAfterMetrics(Map.of("sync", Map.of("staleDomains", java.util.List.of())));
        outcome.setDeltaMetrics(Map.of("beforeStaleDomains", java.util.List.of("analytics"), "afterStaleDomains", java.util.List.of()));
        outcome.setEvaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
        outcome.setEvaluationReason("Sync freshness improved.");
        outcome.setMeasuredFrom(OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        outcome.setMeasuredTo(OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        outcome.setEvaluatedAt(OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        outcome.setCreatedAt(OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        actionOutcomeRepository.save(outcome);

        WbActionOutcomeEntity saved = actionOutcomeRepository.findByActionPlan_Id(actionPlan.getId()).orElseThrow();

        assertEquals(shop.getShopId(), saved.getShop().getShopId());
        assertEquals(ActionOutcomeEvaluationResult.SUCCESS, saved.getEvaluationResult());
        assertEquals("analytics", ((java.util.List<?>) ((Map<?, ?>) saved.getBeforeMetrics().get("sync")).get("staleDomains")).getFirst());
        assertTrue(actionOutcomeRepository.findByIdAndShop_ShopId(saved.getId(), shop.getShopId()).isPresent());
    }
}
