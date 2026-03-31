package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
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
class WbActionPlanRepositoryTest {

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbActionPlanRepository actionPlanRepository;

    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        actionPlanRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("repo-action-plan@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Action Repo Shop")
                .status(ShopStatus.ACTIVE)
                .build());
    }

    @Test
    void payloadAndShopScope_arePersistedForActionPlans() {
        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(ActionPlanSourceType.OPERATOR);
        actionPlan.setIntent(ActionPlanIntent.AI_ANALYSIS);
        actionPlan.setActionType(ActionType.RUN_AI_ANALYSIS);
        actionPlan.setTargetType(ActionTargetType.SHOP);
        actionPlan.setTargetId(shop.getShopId());
        actionPlan.setTitle("Run AI analysis");
        actionPlan.setReasonSummary("Refresh AI insight");
        actionPlan.setProposedPayload(Map.of("intent", "INVENTORY_HEALTH", "limit", 5));
        actionPlan.setRiskLevel(ActionPlanRiskLevel.MEDIUM);
        actionPlan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
        actionPlan.setCreatedAt(OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        actionPlan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        actionPlanRepository.save(actionPlan);

        WbActionPlanEntity saved = actionPlanRepository.findByShop_ShopId(shop.getShopId()).getFirst();

        assertEquals(shop.getShopId(), saved.getShop().getShopId());
        assertEquals(ActionType.RUN_AI_ANALYSIS, saved.getActionType());
        assertEquals("INVENTORY_HEALTH", saved.getProposedPayload().get("intent"));
        assertTrue(actionPlanRepository.findByIdAndShop_ShopId(saved.getId(), shop.getShopId()).isPresent());
    }
}
