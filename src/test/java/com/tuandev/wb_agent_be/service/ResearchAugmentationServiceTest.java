package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.research.KnowledgeSnippetResponse;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResearchAugmentationServiceTest {

    @Mock
    private ResearchKnowledgeService researchKnowledgeService;

    private ResearchAugmentationService service;

    @BeforeEach
    void setUp() {
        service = new ResearchAugmentationService(researchKnowledgeService);
    }

    @Test
    void retrieveForPath_usesBoundedStrategySourcesAndTopN() {
        when(researchKnowledgeService.retrieveRelevantContent(any(), anyString(), anyInt()))
                .thenReturn(List.of(
                        new KnowledgeSnippetResponse(1L, ResearchSourceType.INTERNAL_DOCUMENT, "Strategy Doc", "STRATEGY_ENGINE.md", 0, "content", Map.of())
                ));

        ResearchAugmentationService.ResearchAugmentationBundle bundle = service.retrieveForPath(
                ResearchAugmentationService.ResearchRuntimePath.STRATEGY_GENERATION,
                "growth scale"
        );

        assertTrue(bundle.hasResearch());
        assertEquals("STRATEGY_GENERATION", bundle.runtimePath());
        assertEquals(1, bundle.usedResearchSources().size());
        assertTrue(bundle.researchInfluenceSummary().contains("Strategy Doc"));
        verify(researchKnowledgeService).retrieveRelevantContent(
                Set.of(
                        ResearchSourceType.INTERNAL_DOCUMENT,
                        ResearchSourceType.WB_OFFICIAL_DOC,
                        ResearchSourceType.APPROVED_MARKET_REFERENCE
                ),
                "growth scale",
                3
        );
    }

    @Test
    void retrieveForPath_returnsEmptyMetadataWhenNothingRetrieved() {
        when(researchKnowledgeService.retrieveRelevantContent(any(), anyString(), anyInt())).thenReturn(List.of());

        ResearchAugmentationService.ResearchAugmentationBundle bundle = service.retrieveForPath(
                ResearchAugmentationService.ResearchRuntimePath.COMPETITOR_REASONING,
                "content richness"
        );

        assertFalse(bundle.hasResearch());
        assertEquals(List.of(), bundle.usedResearchSources());
        assertEquals(List.of(), bundle.usedResearchSourceTypes());
    }
}
