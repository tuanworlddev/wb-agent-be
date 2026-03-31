package com.tuandev.wb_agent_be.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalysisResponse;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest;
import com.tuandev.wb_agent_be.domain.dto.ai.AiGeneratedOutput;
import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskRequest;
import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskResponse;
import com.tuandev.wb_agent_be.domain.dto.research.KnowledgeSnippetResponse;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.integration.ai.client.GeminiAiClient;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AiOrchestratorService {

    private final ShopService shopService;
    private final AiContextDataService contextDataService;
    private final AiPromptBuilder aiPromptBuilder;
    private final GeminiAiClient geminiAiClient;
    private final WbAiAnalysisRequestRepository analysisRequestRepository;
    private final WbAiRecommendationRepository recommendationRepository;
    private final RecommendationService recommendationService;
    private final ResearchKnowledgeService researchKnowledgeService;
    private final CopilotIntentRouterService copilotIntentRouterService;
    private final CopilotContextDataService copilotContextDataService;
    private final ObjectMapper objectMapper;

    public AiAnalysisResponse analyzeShop(Long userId, Long shopId, AiAnalyzeRequest request) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        return analyzeShopInternal(shop, request);
    }

    public AiAnalysisResponse analyzeShopInternal(Long shopId, AiAnalyzeRequest request) {
        WbShopEntity shop = shopService.getShopOrThrow(shopId);
        return analyzeShopInternal(shop, request);
    }

    AiAnalysisResponse analyzeShopInternal(WbShopEntity shop, AiAnalyzeRequest request) {
        Map<String, Object> contextJson = contextDataService.buildContext(
                shop.getShopId(),
                request.getIntent(),
                request.getWindowDays(),
                request.getLimit(),
                request.getFilters()
        );
        List<KnowledgeSnippetResponse> researchSnippets = retrieveResearch(request.getIntent(), null);
        Map<String, Object> enrichedContextJson = enrichContext(contextJson, researchSnippets);
        WbAiAnalysisRequestEntity analysisRequest = createAnalysisRequest(
                shop,
                request.getIntent(),
                request.getWindowDays(),
                request.getLimit(),
                request.getFilters(),
                enrichedContextJson,
                researchSnippets
        );

        try {
            String prompt = aiPromptBuilder.buildPrompt(request.getIntent(), enrichedContextJson);
            String rawResponse = geminiAiClient.generateStructuredAnalysis(prompt);
            AiGeneratedOutput structuredOutput = parseOutput(rawResponse);
            WbAiRecommendationEntity recommendation = persistAiRecommendation(shop, analysisRequest, rawResponse, structuredOutput);
            if (request.getIntent().createsRecommendationItems()) {
                recommendationService.createRecommendations(shop, analysisRequest, recommendation);
            }

            analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
            analysisRequest.setCompletedAt(recommendation.getGeneratedAt());
            analysisRequestRepository.save(analysisRequest);

            List<String> usedSources = researchSnippets.stream()
                    .map(KnowledgeSnippetResponse::title)
                    .distinct()
                    .toList();

            return new AiAnalysisResponse(
                    analysisRequest.getId(),
                    request.getIntent(),
                    recommendation.getSummary(),
                    recommendation.getKeyFindings(),
                    recommendation.getReasons(),
                    recommendation.getSuggestedActions(),
                    recommendation.getRiskLevel(),
                    recommendation.getGeneratedAt().toString(),
                    usedSources
            );
        } catch (ResponseStatusException ex) {
            failRequest(analysisRequest, ex.getReason());
            throw ex;
        } catch (Exception ex) {
            failRequest(analysisRequest, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "AI analysis failed", ex);
        }
    }

    public CopilotAskResponse askCopilot(Long userId, Long shopId, CopilotAskRequest request) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        var intent = copilotIntentRouterService.resolveIntent(request);
        var contextBundle = copilotContextDataService.buildContext(userId, shopId, intent, request);
        List<KnowledgeSnippetResponse> researchSnippets = retrieveResearch(intent, request.getQuestion());
        Map<String, Object> enrichedContextJson = enrichContext(contextBundle.contextJson(), researchSnippets);

        Map<String, Object> filtersJson = new HashMap<>();
        filtersJson.put("question", request.getQuestion());
        filtersJson.put("limit", request.getLimit());
        if (request.getProblemId() != null) {
            filtersJson.put("problemId", request.getProblemId());
        }
        if (request.getRecommendationId() != null) {
            filtersJson.put("recommendationId", request.getRecommendationId());
        }
        if (request.getActionPlanId() != null) {
            filtersJson.put("actionPlanId", request.getActionPlanId());
        }
        if (request.getNmId() != null) {
            filtersJson.put("nmId", request.getNmId());
        }

        WbAiAnalysisRequestEntity analysisRequest = createAnalysisRequest(
                shop,
                intent,
                null,
                request.getLimit(),
                filtersJson,
                enrichedContextJson,
                researchSnippets
        );

        try {
            String prompt = aiPromptBuilder.buildPrompt(intent, enrichedContextJson, request.getQuestion());
            String rawResponse = geminiAiClient.generateStructuredAnalysis(prompt);
            AiGeneratedOutput structuredOutput = parseOutput(rawResponse);
            WbAiRecommendationEntity recommendation = persistAiRecommendation(shop, analysisRequest, rawResponse, structuredOutput);

            analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
            analysisRequest.setCompletedAt(recommendation.getGeneratedAt());
            analysisRequestRepository.save(analysisRequest);

            List<String> usedSources = researchSnippets.stream()
                    .map(KnowledgeSnippetResponse::title)
                    .distinct()
                    .toList();

            return new CopilotAskResponse(
                    analysisRequest.getId(),
                    intent,
                    request.getQuestion(),
                    structuredOutput.summary(),
                    structuredOutput.keyFindings(),
                    structuredOutput.reasons(),
                    structuredOutput.suggestedActions(),
                    structuredOutput.riskLevel(),
                    recommendation.getGeneratedAt().toString(),
                    usedSources,
                    contextBundle.linkedProblems(),
                    contextBundle.linkedRecommendations(),
                    contextBundle.linkedActions(),
                    contextBundle.linkedStrategies()
            );
        } catch (ResponseStatusException ex) {
            failRequest(analysisRequest, ex.getReason());
            throw ex;
        } catch (Exception ex) {
            failRequest(analysisRequest, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Copilot request failed", ex);
        }
    }

    private List<KnowledgeSnippetResponse> retrieveResearch(com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent intent,
                                                            String sellerQuestion) {
        return researchKnowledgeService.retrieveRelevantContent(
                null,
                buildSearchQuery(intent, sellerQuestion),
                3
        );
    }

    private String buildSearchQuery(com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent intent, String sellerQuestion) {
        if (sellerQuestion != null && !sellerQuestion.isBlank()) {
            return sellerQuestion.trim();
        }
        return intent.name().replace("_", " ").toLowerCase();
    }

    private Map<String, Object> enrichContext(Map<String, Object> contextJson, List<KnowledgeSnippetResponse> researchSnippets) {
        Map<String, Object> enrichedContextJson = new HashMap<>(contextJson);
        if (!researchSnippets.isEmpty()) {
            enrichedContextJson.put("approved_research", researchSnippets);
        }
        return enrichedContextJson;
    }

    private WbAiAnalysisRequestEntity createAnalysisRequest(WbShopEntity shop,
                                                            com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent intent,
                                                            Integer windowDays,
                                                            Integer itemLimit,
                                                            Map<String, Object> filtersJson,
                                                            Map<String, Object> contextJson,
                                                            List<KnowledgeSnippetResponse> researchSnippets) {
        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(intent);
        analysisRequest.setStatus(AiAnalysisStatus.PENDING);
        analysisRequest.setWindowDays(windowDays);
        analysisRequest.setItemLimit(itemLimit);
        analysisRequest.setFiltersJson(filtersJson);
        analysisRequest.setContextJson(contextJson);
        analysisRequest.setUsedResearchSnippets(mapUsedResearch(researchSnippets));
        analysisRequest.setRequestedAt(OffsetDateTime.now());
        return analysisRequestRepository.save(analysisRequest);
    }

    private List<Map<String, Object>> mapUsedResearch(List<KnowledgeSnippetResponse> researchSnippets) {
        return researchSnippets.stream()
                .map(snippet -> {
                    Map<String, Object> item = new HashMap<>();
                    item.put("sourceId", snippet.sourceId());
                    item.put("sourceType", snippet.sourceType().name());
                    item.put("title", snippet.title());
                    item.put("chunkIndex", snippet.chunkIndex());
                    return item;
                })
                .toList();
    }

    private WbAiRecommendationEntity persistAiRecommendation(WbShopEntity shop,
                                                             WbAiAnalysisRequestEntity analysisRequest,
                                                             String rawResponse,
                                                             AiGeneratedOutput structuredOutput) {
        WbAiRecommendationEntity recommendation = new WbAiRecommendationEntity();
        recommendation.setAnalysisRequest(analysisRequest);
        recommendation.setShop(shop);
        recommendation.setModelName(geminiAiClient.modelName());
        recommendation.setSummary(structuredOutput.summary());
        recommendation.setKeyFindings(structuredOutput.keyFindings());
        recommendation.setReasons(structuredOutput.reasons());
        recommendation.setSuggestedActions(structuredOutput.suggestedActions());
        recommendation.setRiskLevel(structuredOutput.riskLevel());
        recommendation.setRawResponse(parseRawResponse(rawResponse));
        recommendation.setGeneratedAt(OffsetDateTime.now());
        return recommendationRepository.save(recommendation);
    }

    private AiGeneratedOutput parseOutput(String rawResponse) {
        try {
            AiGeneratedOutput output = objectMapper.readValue(rawResponse, AiGeneratedOutput.class);
            if (output.summary() == null || output.summary().isBlank()) {
                throw new IllegalStateException("AI output missing summary");
            }
            return new AiGeneratedOutput(
                    output.summary().trim(),
                    safeList(output.keyFindings()),
                    safeList(output.reasons()),
                    safeList(output.suggestedActions()),
                    output.riskLevel() == null ? AiRiskLevel.MEDIUM : output.riskLevel()
            );
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to parse AI output", ex);
        }
    }

    private Map<String, Object> parseRawResponse(String rawResponse) {
        try {
            return objectMapper.readValue(rawResponse, new TypeReference<>() {
            });
        } catch (Exception ex) {
            return Map.of("rawText", rawResponse);
        }
    }

    private List<String> safeList(List<String> values) {
        return values == null ? List.of() : values.stream().map(String::trim).filter(value -> !value.isBlank()).toList();
    }

    private void failRequest(WbAiAnalysisRequestEntity analysisRequest, String errorMessage) {
        analysisRequest.setStatus(AiAnalysisStatus.FAILED);
        analysisRequest.setCompletedAt(OffsetDateTime.now());
        analysisRequest.setErrorMessage(sanitizeError(errorMessage));
        analysisRequestRepository.save(analysisRequest);
    }

    private String sanitizeError(String message) {
        if (message == null || message.isBlank()) {
            return "AI analysis failed";
        }
        String normalized = message.replaceAll("[\\r\\n\\t]+", " ").trim();
        return normalized.length() > 1000 ? normalized.substring(0, 1000) : normalized;
    }
}
