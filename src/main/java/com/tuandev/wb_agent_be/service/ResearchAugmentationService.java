package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.research.KnowledgeSnippetResponse;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ResearchAugmentationService {

    private final ResearchKnowledgeService researchKnowledgeService;

    @Transactional(readOnly = true)
    public ResearchAugmentationBundle retrieveForPath(ResearchRuntimePath runtimePath, String query) {
        List<KnowledgeSnippetResponse> snippets = researchKnowledgeService.retrieveRelevantContent(
                runtimePath.allowedSourceTypes(),
                query,
                runtimePath.topNChunks()
        );
        if (snippets.isEmpty()) {
            return ResearchAugmentationBundle.empty(runtimePath, query);
        }

        List<Map<String, Object>> usedSources = snippets.stream()
                .map(snippet -> Map.<String, Object>of(
                        "sourceId", snippet.sourceId(),
                        "sourceType", snippet.sourceType().name(),
                        "title", snippet.title(),
                        "sourceReference", snippet.sourceReference(),
                        "chunkIndex", snippet.chunkIndex()
                ))
                .toList();

        List<String> titles = snippets.stream()
                .map(KnowledgeSnippetResponse::title)
                .filter(title -> title != null && !title.isBlank())
                .distinct()
                .limit(3)
                .toList();

        Set<String> sourceTypesUsed = snippets.stream()
                .map(KnowledgeSnippetResponse::sourceType)
                .map(Enum::name)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));

        String influenceSummary = "Approved "
                + String.join(", ", sourceTypesUsed)
                + " guidance from "
                + String.join(", ", titles)
                + " was used as bounded reference context for "
                + runtimePath.summaryLabel()
                + ".";

        return new ResearchAugmentationBundle(
                runtimePath.name(),
                query,
                usedSources,
                List.copyOf(sourceTypesUsed),
                influenceSummary
        );
    }

    public enum ResearchRuntimePath {
        STRATEGY_GENERATION(
                EnumSet.of(
                        ResearchSourceType.INTERNAL_DOCUMENT,
                        ResearchSourceType.WB_OFFICIAL_DOC,
                        ResearchSourceType.APPROVED_MARKET_REFERENCE
                ),
                3,
                "strategy generation"
        ),
        RECOMMENDATION_GENERATION(
                EnumSet.of(
                        ResearchSourceType.INTERNAL_DOCUMENT,
                        ResearchSourceType.WB_OFFICIAL_DOC,
                        ResearchSourceType.APPROVED_MARKET_REFERENCE
                ),
                2,
                "recommendation generation"
        ),
        COMPETITOR_REASONING(
                EnumSet.of(
                        ResearchSourceType.INTERNAL_DOCUMENT,
                        ResearchSourceType.WB_OFFICIAL_DOC,
                        ResearchSourceType.APPROVED_MARKET_REFERENCE,
                        ResearchSourceType.APPROVED_COMPETITOR_PAGE
                ),
                2,
                "competitor reasoning"
        );

        private final Set<ResearchSourceType> allowedSourceTypes;
        private final int topNChunks;
        private final String summaryLabel;

        ResearchRuntimePath(Set<ResearchSourceType> allowedSourceTypes, int topNChunks, String summaryLabel) {
            this.allowedSourceTypes = allowedSourceTypes;
            this.topNChunks = topNChunks;
            this.summaryLabel = summaryLabel;
        }

        public Set<ResearchSourceType> allowedSourceTypes() {
            return allowedSourceTypes;
        }

        public int topNChunks() {
            return topNChunks;
        }

        public String summaryLabel() {
            return summaryLabel;
        }
    }

    public record ResearchAugmentationBundle(
            String runtimePath,
            String query,
            List<Map<String, Object>> usedResearchSources,
            List<String> usedResearchSourceTypes,
            String researchInfluenceSummary
    ) {
        static ResearchAugmentationBundle empty(ResearchRuntimePath runtimePath, String query) {
            return new ResearchAugmentationBundle(runtimePath.name(), query, List.of(), List.of(), null);
        }

        public boolean hasResearch() {
            return !usedResearchSources.isEmpty();
        }

        public Map<String, Object> toMetadata() {
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("researchRuntimePath", runtimePath);
            metadata.put("researchQuery", query);
            metadata.put("usedResearchSourceTypes", usedResearchSourceTypes);
            metadata.put("usedResearchSources", usedResearchSources);
            metadata.put("researchInfluenceSummary", researchInfluenceSummary);
            metadata.put("researchChunkCount", usedResearchSources.size());
            return metadata;
        }
    }
}
