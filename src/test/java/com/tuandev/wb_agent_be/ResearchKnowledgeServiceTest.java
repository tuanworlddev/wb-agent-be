package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.dto.research.KnowledgeSnippetResponse;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.WbResearchChunkEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchSourceEntity;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import com.tuandev.wb_agent_be.service.ControlPlaneService;
import com.tuandev.wb_agent_be.service.ResearchKnowledgeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.domain.Pageable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResearchKnowledgeServiceTest {

    @Mock
    private WbResearchChunkRepository chunkRepository;

    @Mock
    private ControlPlaneService controlPlaneService;

    private ResearchKnowledgeService researchKnowledgeService;

    @BeforeEach
    void setUp() {
        researchKnowledgeService = new ResearchKnowledgeService(chunkRepository, controlPlaneService);
    }

    @Test
    void retrieveRelevantContent_returnsEmptyWhenFeatureDisabled() {
        when(controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION)).thenReturn(false);

        List<KnowledgeSnippetResponse> result = researchKnowledgeService.retrieveRelevantContent(null, "query", 5);

        assertTrue(result.isEmpty());
    }

    @Test
    void retrieveRelevantContent_returnsEmptyWhenNoSourceTypesAllowed() {
        when(controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION)).thenReturn(true);
        when(controlPlaneService.isResearchSourceAllowed(any())).thenReturn(false);

        List<KnowledgeSnippetResponse> result = researchKnowledgeService.retrieveRelevantContent(Set.of(ResearchSourceType.WB_OFFICIAL_DOC), "query", 5);

        assertTrue(result.isEmpty());
    }

    @Test
    void retrieveRelevantContent_returnsChunks() {
        when(controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION)).thenReturn(true);
        when(controlPlaneService.isResearchSourceAllowed(any())).thenReturn(true);

        WbResearchSourceEntity source = new WbResearchSourceEntity();
        source.setId(10L);
        source.setSourceType(ResearchSourceType.WB_OFFICIAL_DOC);
        source.setTitle("API Docs");
        source.setSourceReference("url");

        WbResearchChunkEntity chunk = new WbResearchChunkEntity();
        chunk.setId(100L);
        chunk.setSource(source);
        chunk.setChunkIndex(1);
        chunk.setChunkText("Query content");
        chunk.setNormalizedMetadata(Map.of("key", "value"));

        when(chunkRepository.findCandidateChunks(any(Collection.class), any(Pageable.class))).thenReturn(List.of(chunk));

        List<KnowledgeSnippetResponse> result = researchKnowledgeService.retrieveRelevantContent(null, "query", 5);

        assertEquals(1, result.size());
        assertEquals(10L, result.get(0).sourceId());
        assertEquals(ResearchSourceType.WB_OFFICIAL_DOC, result.get(0).sourceType());
        assertEquals("API Docs", result.get(0).title());
        assertEquals("Query content", result.get(0).chunkText());
    }

    @Test
    void retrieveRelevantContent_ranksByTokenOverlap() {
        when(controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION)).thenReturn(true);
        when(controlPlaneService.isResearchSourceAllowed(any())).thenReturn(true);

        WbResearchSourceEntity source = new WbResearchSourceEntity();
        source.setId(11L);
        source.setSourceType(ResearchSourceType.INTERNAL_DOCUMENT);
        source.setTitle("Runbook");
        source.setSourceReference("runbook.md");

        WbResearchChunkEntity stronger = new WbResearchChunkEntity();
        stronger.setSource(source);
        stronger.setChunkIndex(0);
        stronger.setChunkText("inventory recovery low stock restock conversion blockers");

        WbResearchChunkEntity weaker = new WbResearchChunkEntity();
        weaker.setSource(source);
        weaker.setChunkIndex(1);
        weaker.setChunkText("inventory recovery only");

        when(chunkRepository.findCandidateChunks(any(Collection.class), any(Pageable.class)))
                .thenReturn(List.of(weaker, stronger));

        List<KnowledgeSnippetResponse> result = researchKnowledgeService.retrieveRelevantContent(
                Set.of(ResearchSourceType.INTERNAL_DOCUMENT),
                "inventory recovery low stock restock conversion blockers Strategy Jacket",
                2
        );

        assertEquals(2, result.size());
        assertEquals("inventory recovery low stock restock conversion blockers", result.get(0).chunkText());
    }
}
