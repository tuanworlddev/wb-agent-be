package com.tuandev.wb_agent_be.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneUpdateRequest;
import com.tuandev.wb_agent_be.domain.dto.research.KnowledgeSnippetResponse;
import com.tuandev.wb_agent_be.domain.dto.research.ResearchSourceResponse;
import com.tuandev.wb_agent_be.domain.dto.research.ResearchSourceUpsertRequest;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchDocumentRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
@TestPropertySource(properties = "research.ingestion.internal-document-root=src/test/resources/research")
class ResearchIngestionServiceTest {

    @Autowired
    private ResearchIngestionService researchIngestionService;
    @Autowired
    private ResearchKnowledgeService researchKnowledgeService;
    @Autowired
    private ControlPlaneService controlPlaneService;
    @Autowired
    private WbResearchSourceRepository sourceRepository;
    @Autowired
    private WbResearchDocumentRepository documentRepository;
    @Autowired
    private WbResearchChunkRepository chunkRepository;
    @Autowired
    private WbControlPlaneConfigRepository controlPlaneConfigRepository;
    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        chunkRepository.deleteAll();
        documentRepository.deleteAll();
        sourceRepository.deleteAll();
        controlPlaneConfigRepository.deleteAll();
    }

    @Test
    void ingestInternalDocument_buildsDocumentAndChunks() {
        ResearchSourceResponse created = researchIngestionService.upsertSource(
                9L,
                new ResearchSourceUpsertRequest(
                        ResearchSourceType.INTERNAL_DOCUMENT,
                        "internal-runbook.md",
                        "Internal runbook",
                        true,
                        null
                )
        ).response();

        ResearchSourceResponse ingested = researchIngestionService.ingestSource(9L, created.id());

        assertEquals(ResearchIngestionStatus.INDEXED, ingested.ingestionStatus());
        assertEquals(1L, ingested.contentVersion());
        assertTrue(ingested.chunkCount() > 0);
        assertTrue(documentRepository.findBySource_Id(created.id()).orElseThrow().getParsedText().contains("ingestion service should behave"));
    }

    @Test
    void ingestUnchangedDocument_isDuplicateSafe() {
        ResearchSourceResponse created = researchIngestionService.upsertSource(
                9L,
                new ResearchSourceUpsertRequest(
                        ResearchSourceType.INTERNAL_DOCUMENT,
                        "internal-runbook.md",
                        null,
                        true,
                        null
                )
        ).response();

        ResearchSourceResponse first = researchIngestionService.ingestSource(9L, created.id());
        ResearchSourceResponse second = researchIngestionService.ingestSource(9L, created.id());

        assertEquals(ResearchIngestionStatus.UNCHANGED, second.ingestionStatus());
        assertEquals(first.lastContentChecksum(), second.lastContentChecksum());
        assertEquals(first.contentVersion(), second.contentVersion());
        assertEquals(first.chunkCount(), second.chunkCount());
    }

    @Test
    void policyBlocksDisallowedSourceType() throws Exception {
        controlPlaneService.updatePolicy(
                9L,
                ControlPlaneConfigKey.ALLOWED_RESEARCH_SOURCES,
                new AdminControlPlaneUpdateRequest(objectMapper.readTree("[\"WB_OFFICIAL_DOC\"]"), true)
        );

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> researchIngestionService.upsertSource(
                9L,
                new ResearchSourceUpsertRequest(
                        ResearchSourceType.INTERNAL_DOCUMENT,
                        "internal-runbook.md",
                        null,
                        true,
                        null
                )
        ));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void failedRemoteFetch_marksSourceFailed() {
        ResearchSourceResponse created = researchIngestionService.upsertSource(
                9L,
                new ResearchSourceUpsertRequest(
                        ResearchSourceType.APPROVED_MARKET_REFERENCE,
                        "https://127.0.0.1:9/unreachable",
                        "Unreachable market page",
                        true,
                        null
                )
        ).response();

        assertThrows(ResponseStatusException.class, () -> researchIngestionService.ingestSource(9L, created.id()));

        ResearchSourceResponse failed = researchIngestionService.getSource(created.id());
        assertEquals(ResearchIngestionStatus.FAILED, failed.ingestionStatus());
        assertFalse(failed.lastError() == null || failed.lastError().isBlank());
    }

    @Test
    void retrievalReturnsRelevantKnowledgeChunks() {
        ResearchSourceResponse created = researchIngestionService.upsertSource(
                9L,
                new ResearchSourceUpsertRequest(
                        ResearchSourceType.INTERNAL_DOCUMENT,
                        "internal-runbook.md",
                        null,
                        true,
                        null
                )
        ).response();
        researchIngestionService.ingestSource(9L, created.id());

        List<KnowledgeSnippetResponse> results = researchKnowledgeService.retrieveRelevantContent(
                List.of(ResearchSourceType.INTERNAL_DOCUMENT),
                "duplicate",
                5
        );

        assertFalse(results.isEmpty());
        assertTrue(results.getFirst().chunkText().toLowerCase().contains("duplicate"));
    }
}
