package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationSourceType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyTimeHorizon;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSkuProblemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.integration.ai.client.GeminiAiClient;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CopilotApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbSkuProblemRepository skuProblemRepository;

    @Autowired
    private WbRecommendationRepository recommendationRepository;

    @Autowired
    private WbActionPlanRepository actionPlanRepository;

    @Autowired
    private WbStrategyRepository strategyRepository;

    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;

    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;

    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    private GeminiAiClient geminiAiClient;

    private String jwt;
    private Long shopId;

    @BeforeEach
    void setUp() {
        aiRecommendationRepository.deleteAll();
        analysisRequestRepository.deleteAll();
        actionPlanRepository.deleteAll();
        recommendationRepository.deleteAll();
        skuProblemRepository.deleteAll();
        strategyRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("copilot-owner@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Copilot Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(523880001L);
        card.setImtId(90001L);
        card.setTitle("Winter Coat");
        card.setBrand("North");
        card.setSubjectName("Coat");
        card.setIsActive(true);
        card = cardRepository.save(card);

        WbSkuProblemEntity problem = new WbSkuProblemEntity();
        problem.setShop(shop);
        problem.setCard(card);
        problem.setNmId(card.getNmId());
        problem.setProblemType(SkuProblemType.LOW_CONVERSION);
        problem.setSeverity(SkuProblemSeverity.HIGH);
        problem.setScore(83);
        problem.setTitle("Low conversion on Winter Coat");
        problem.setSummary("Traffic exists but the SKU is not converting.");
        problem.setReason("Views are healthy while add-to-cart remains weak.");
        problem.setSuggestedAction("PREPARE_LISTING_UPDATE");
        problem.setSignals(Map.of("views", 180, "addToCartRate", 2));
        problem.setStatus(SkuProblemStatus.OPEN);
        problem.setFirstDetectedAt(OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        problem.setLastDetectedAt(OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        problem.setCreatedAt(OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        problem.setUpdatedAt(OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        problem = skuProblemRepository.save(problem);

        WbRecommendationEntity recommendation = new WbRecommendationEntity();
        recommendation.setShop(shop);
        recommendation.setSourceType(RecommendationSourceType.SKU_PROBLEM);
        recommendation.setSkuProblem(problem);
        recommendation.setIntent(AiAnalysisIntent.SLOW_MOVERS);
        recommendation.setPriority(RecommendationPriority.HIGH);
        recommendation.setRiskLevel(com.tuandev.wb_agent_be.domain.entity.AiRiskLevel.HIGH);
        recommendation.setStatus(RecommendationStatus.OPEN);
        recommendation.setTitle("Fix conversion blockers on Winter Coat");
        recommendation.setSummary("Traffic exists, but this SKU is failing to convert cleanly.");
        recommendation.setReason("Views are strong and add-to-cart is weak.");
        recommendation.setSuggestedAction("PREPARE_LISTING_UPDATE");
        recommendation.setDedupeKey("sku-problem-low-conversion-523880001");
        recommendation.setProblemType(SkuProblemType.LOW_CONVERSION);
        recommendation.setNmId(card.getNmId());
        recommendation.setCardId(card.getId());
        recommendation.setCreatedAt(OffsetDateTime.parse("2026-03-30T03:00:00Z"));
        recommendation.setUpdatedAt(OffsetDateTime.parse("2026-03-30T03:00:00Z"));
        recommendation = recommendationRepository.save(recommendation);

        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(ActionPlanSourceType.SYSTEM);
        actionPlan.setIntent(ActionPlanIntent.LISTING_OPTIMIZATION);
        actionPlan.setActionType(ActionType.PREPARE_LISTING_UPDATE);
        actionPlan.setTargetType(ActionTargetType.RECOMMENDATION);
        actionPlan.setTargetId(recommendation.getId());
        actionPlan.setTitle("Prepare listing update for Winter Coat");
        actionPlan.setReasonSummary("Low conversion remains unresolved on Winter Coat.");
        actionPlan.setProposedPayload(Map.of("nmId", card.getNmId()));
        actionPlan.setRiskLevel(ActionPlanRiskLevel.MEDIUM);
        actionPlan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
        actionPlan.setExecutionMode(ActionExecutionMode.MANUAL_ONLY);
        actionPlan.setCreatedAt(OffsetDateTime.parse("2026-03-30T04:00:00Z"));
        actionPlan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T04:00:00Z"));
        actionPlan.setPolicyDetails(Map.of("approvalRequired", true));
        actionPlan.setPlanningDetails(Map.of("sequencingOrder", 1));
        actionPlan.setContextDetails(Map.of(
                "linkedRecommendationId", recommendation.getId(),
                "linkedProblemId", problem.getId(),
                "linkedProblemType", problem.getProblemType().name(),
                "nmId", card.getNmId(),
                "cardId", card.getId(),
                "productTitle", card.getTitle()
        ));
        actionPlanRepository.save(actionPlan);

        WbStrategyEntity strategy = new WbStrategyEntity();
        strategy.setShop(shop);
        strategy.setStrategyType(StrategyType.OPTIMIZATION);
        strategy.setTitle("Improve conversion proof");
        strategy.setSummary("Fix listing friction before more traffic.");
        strategy.setPriorityScore(78);
        strategy.setRiskLevel(ActionPlanRiskLevel.MEDIUM);
        strategy.setTimeHorizon(StrategyTimeHorizon.SHORT);
        strategy.setFocusProducts(List.of(Map.of("card_id", card.getId(), "nm_id", card.getNmId())));
        strategy.setSupportingSignals(Map.of("plannedActionOrder", List.of("PREPARE_LISTING_UPDATE")));
        strategy.setStatus(StrategyStatus.ACTIVE);
        strategy.setCreatedAt(OffsetDateTime.parse("2026-03-30T05:00:00Z"));
        strategy.setUpdatedAt(OffsetDateTime.parse("2026-03-30T05:00:00Z"));
        strategyRepository.save(strategy);

        when(geminiAiClient.generateStructuredAnalysis(anyString())).thenReturn("""
                {
                  "summary": "Fix Winter Coat first because it has the clearest active conversion problem.",
                  "key_findings": ["Winter Coat has an open low-conversion problem", "A listing update action is already prepared"],
                  "reasons": ["The problem is high severity", "The prepared action already points to a safe next step"],
                  "suggested_actions": ["Approve the listing update preparation", "Review the product detail problem context"],
                  "risk_level": "HIGH"
                }
                """);
        when(geminiAiClient.modelName()).thenReturn("gemini-mock");
    }

    @Test
    void copilotAsk_returnsGroundedResponseAndPersistsAnalysis() throws Exception {
        CopilotAskRequest request = new CopilotAskRequest();
        request.setQuestion("What should I fix today?");
        request.setLimit(3);

        mockMvc.perform(post("/api/shops/{shopId}/copilot/ask", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("TOP_PRIORITIES_TODAY"))
                .andExpect(jsonPath("$.summary").value("Fix Winter Coat first because it has the clearest active conversion problem."))
                .andExpect(jsonPath("$.top_issues", hasSize(2)))
                .andExpect(jsonPath("$.linked_problems", hasSize(1)))
                .andExpect(jsonPath("$.linked_recommendations", hasSize(1)))
                .andExpect(jsonPath("$.linked_actions", hasSize(1)))
                .andExpect(jsonPath("$.linked_problems[0].nmId").value(523880001L))
                .andExpect(jsonPath("$.linked_actions[0].suggestedAction").value("PREPARE_LISTING_UPDATE"));

        List<WbAiAnalysisRequestEntity> requests = analysisRequestRepository.findAll();
        List<WbAiRecommendationEntity> results = aiRecommendationRepository.findAll();

        assertEquals(1, requests.size());
        assertEquals(1, results.size());
        assertEquals(AiAnalysisIntent.TOP_PRIORITIES_TODAY, requests.getFirst().getIntent());
        assertTrue(requests.getFirst().getContextJson().containsKey("sku_problems"));
        assertTrue(results.getFirst().getSummary().contains("Winter Coat"));
    }
}
