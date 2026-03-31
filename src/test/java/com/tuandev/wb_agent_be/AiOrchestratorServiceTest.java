package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalysisResponse;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest;
import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskRequest;
import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskResponse;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.integration.ai.client.GeminiAiClient;
import com.tuandev.wb_agent_be.service.AiContextDataService;
import com.tuandev.wb_agent_be.service.AiOrchestratorService;
import com.tuandev.wb_agent_be.service.AiPromptBuilder;
import com.tuandev.wb_agent_be.service.CopilotContextDataService;
import com.tuandev.wb_agent_be.service.CopilotIntentRouterService;
import com.tuandev.wb_agent_be.service.ResearchKnowledgeService;
import com.tuandev.wb_agent_be.service.RecommendationService;
import com.tuandev.wb_agent_be.service.ShopService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiOrchestratorServiceTest {

    @Mock
    private ShopService shopService;

    @Mock
    private AiContextDataService contextDataService;

    @Mock
    private AiPromptBuilder aiPromptBuilder;

    @Mock
    private GeminiAiClient geminiAiClient;

    @Mock
    private WbAiAnalysisRequestRepository analysisRequestRepository;

    @Mock
    private WbAiRecommendationRepository recommendationRepository;

    @Mock
    private RecommendationService recommendationService;

    @Mock
    private ResearchKnowledgeService researchKnowledgeService;

    @Mock
    private CopilotIntentRouterService copilotIntentRouterService;

    @Mock
    private CopilotContextDataService copilotContextDataService;

    private AiOrchestratorService aiOrchestratorService;

    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        aiOrchestratorService = new AiOrchestratorService(
                shopService,
                contextDataService,
                aiPromptBuilder,
                geminiAiClient,
                analysisRequestRepository,
                recommendationRepository,
                recommendationService,
                researchKnowledgeService,
                copilotIntentRouterService,
                copilotContextDataService,
                new ObjectMapper()
        );
        shop = new WbShopEntity();
        shop.setShopId(22L);
        shop.setName("Seller Shop");
    }

    @Test
    void analyzeShop_persistsRequestAndRecommendation() {
        AiAnalyzeRequest request = new AiAnalyzeRequest();
        request.setIntent(AiAnalysisIntent.AD_CANDIDATES);
        request.setWindowDays(14);
        request.setLimit(5);
        request.setFilters(Map.of("subjectNames", List.of("denim")));

        Map<String, Object> context = Map.of("products", List.of(Map.of("nmId", 1001L)));

        when(shopService.getOwnedShopOrThrow(7L, 22L)).thenReturn(shop);
        when(contextDataService.buildContext(22L, AiAnalysisIntent.AD_CANDIDATES, 14, 5, request.getFilters())).thenReturn(context);
        when(researchKnowledgeService.retrieveRelevantContent(null, "ad candidates", 3)).thenReturn(List.of());
        when(aiPromptBuilder.buildPrompt(eq(AiAnalysisIntent.AD_CANDIDATES), any())).thenReturn("prompt");
        when(geminiAiClient.generateStructuredAnalysis("prompt")).thenReturn("""
                {
                  "summary": "Promote the denim bestseller.",
                  "key_findings": ["Strong order velocity"],
                  "reasons": ["Stock is healthy"],
                  "suggested_actions": ["Increase ad budget moderately"],
                  "risk_level": "LOW"
                }
                """);
        when(geminiAiClient.modelName()).thenReturn("gemini-test");
        when(analysisRequestRepository.save(any(WbAiAnalysisRequestEntity.class))).thenAnswer(invocation -> {
            WbAiAnalysisRequestEntity entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(101L);
            }
            return entity;
        });
        when(recommendationRepository.save(any(WbAiRecommendationEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(recommendationService.createRecommendations(any(), any(), any())).thenReturn(List.of(new WbRecommendationEntity()));

        AiAnalysisResponse response = aiOrchestratorService.analyzeShop(7L, 22L, request);

        ArgumentCaptor<WbAiAnalysisRequestEntity> requestCaptor = ArgumentCaptor.forClass(WbAiAnalysisRequestEntity.class);
        verify(analysisRequestRepository, org.mockito.Mockito.atLeastOnce()).save(requestCaptor.capture());
        WbAiAnalysisRequestEntity finalRequest = requestCaptor.getValue();

        assertEquals(101L, response.analysisId());
        assertEquals(AiAnalysisIntent.AD_CANDIDATES, response.intent());
        assertEquals("Promote the denim bestseller.", response.summary());
        assertEquals(AiRiskLevel.LOW, response.riskLevel());
        assertEquals(AiAnalysisStatus.COMPLETED, finalRequest.getStatus());
        assertNotNull(finalRequest.getCompletedAt());
        assertEquals(context, finalRequest.getContextJson());

        ArgumentCaptor<WbAiRecommendationEntity> recommendationCaptor = ArgumentCaptor.forClass(WbAiRecommendationEntity.class);
        verify(recommendationRepository).save(recommendationCaptor.capture());
        WbAiRecommendationEntity savedRecommendation = recommendationCaptor.getValue();
        assertEquals("gemini-test", savedRecommendation.getModelName());
        assertEquals(List.of("Strong order velocity"), savedRecommendation.getKeyFindings());
        assertEquals(List.of("Increase ad budget moderately"), savedRecommendation.getSuggestedActions());
        verify(recommendationService).createRecommendations(shop, finalRequest, savedRecommendation);
    }

    @Test
    void askCopilot_persistsRequestAndDoesNotCreateRecommendationItems() {
        CopilotAskRequest request = new CopilotAskRequest();
        request.setQuestion("What should I fix today?");
        request.setLimit(3);

        Map<String, Object> context = Map.of("sku_problems", List.of(Map.of("nmId", 1001L, "problemType", "LOW_CONVERSION")));

        when(shopService.getOwnedShopOrThrow(7L, 22L)).thenReturn(shop);
        when(copilotIntentRouterService.resolveIntent(request)).thenReturn(AiAnalysisIntent.TOP_PRIORITIES_TODAY);
        when(copilotContextDataService.buildContext(7L, 22L, AiAnalysisIntent.TOP_PRIORITIES_TODAY, request))
                .thenReturn(new CopilotContextDataService.CopilotContextBundle(context, List.of(), List.of(), List.of(), List.of()));
        when(researchKnowledgeService.retrieveRelevantContent(null, "What should I fix today?", 3)).thenReturn(List.of());
        when(aiPromptBuilder.buildPrompt(eq(AiAnalysisIntent.TOP_PRIORITIES_TODAY), any(), eq("What should I fix today?")))
                .thenReturn("copilot-prompt");
        when(geminiAiClient.generateStructuredAnalysis("copilot-prompt")).thenReturn("""
                {
                  "summary": "Fix the low-conversion SKU first.",
                  "key_findings": ["One SKU has the strongest urgency"],
                  "reasons": ["Conversion weakness is already visible in the structured problem layer"],
                  "suggested_actions": ["Prepare a listing update for the affected SKU"],
                  "risk_level": "HIGH"
                }
                """);
        when(geminiAiClient.modelName()).thenReturn("gemini-test");
        when(analysisRequestRepository.save(any(WbAiAnalysisRequestEntity.class))).thenAnswer(invocation -> {
            WbAiAnalysisRequestEntity entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(202L);
            }
            return entity;
        });
        when(recommendationRepository.save(any(WbAiRecommendationEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CopilotAskResponse response = aiOrchestratorService.askCopilot(7L, 22L, request);

        assertEquals(202L, response.analysisId());
        assertEquals(AiAnalysisIntent.TOP_PRIORITIES_TODAY, response.intent());
        assertEquals("Fix the low-conversion SKU first.", response.summary());
        assertEquals(List.of("One SKU has the strongest urgency"), response.topIssues());
        assertEquals(AiRiskLevel.HIGH, response.riskLevel());
        verify(recommendationService, org.mockito.Mockito.never()).createRecommendations(any(), any(), any());
    }
}
