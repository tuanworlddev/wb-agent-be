package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.research.KnowledgeSnippetResponse;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.WbResearchChunkEntity;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ResearchKnowledgeService {

    private static final Pattern TOKEN_SPLIT = Pattern.compile("[^\\p{L}\\p{N}]+");

    private final WbResearchChunkRepository chunkRepository;
    private final ControlPlaneService controlPlaneService;

    @Transactional(readOnly = true)
    public List<KnowledgeSnippetResponse> retrieveRelevantContent(Collection<ResearchSourceType> sourceTypes,
                                                                 String query,
                                                                 int limit) {
        if (!controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION)) {
            return List.of();
        }

        Set<ResearchSourceType> effectiveTypes = sourceTypes == null || sourceTypes.isEmpty()
                ? EnumSet.allOf(ResearchSourceType.class)
                : EnumSet.copyOf(sourceTypes);

        effectiveTypes.removeIf(type -> !controlPlaneService.isResearchSourceAllowed(type));
        if (effectiveTypes.isEmpty()) {
            return List.of();
        }

        int boundedLimit = Math.max(1, Math.min(limit, 10));
        String normalizedQuery = query == null || query.isBlank() ? null : query.trim();
        List<WbResearchChunkEntity> ranked = rankChunks(effectiveTypes, normalizedQuery, boundedLimit);
        return ranked.stream()
                .map(this::toResponse)
                .toList();
    }

    private List<WbResearchChunkEntity> rankChunks(Set<ResearchSourceType> effectiveTypes,
                                                   String query,
                                                   int boundedLimit) {
        if (query == null) {
            return chunkRepository.findCandidateChunks(
                    effectiveTypes,
                    PageRequest.of(0, boundedLimit)
            );
        }

        List<String> tokens = TOKEN_SPLIT.splitAsStream(query.toLowerCase())
                .map(String::trim)
                .filter(token -> token.length() >= 3)
                .distinct()
                .limit(12)
                .toList();
        if (tokens.isEmpty()) {
            return chunkRepository.findCandidateChunks(
                    effectiveTypes,
                    PageRequest.of(0, boundedLimit)
            );
        }

        int candidateLimit = Math.min(Math.max(boundedLimit * 10, 20), 100);
        return chunkRepository.findCandidateChunks(
                        effectiveTypes,
                        PageRequest.of(0, candidateLimit)
                ).stream()
                .map(chunk -> new RankedChunk(chunk, matchScore(chunk, tokens)))
                .filter(ranked -> ranked.score() > 0)
                .sorted(Comparator.comparing(RankedChunk::score).reversed()
                        .thenComparing(ranked -> ranked.chunk().getSource().getUpdatedAt(), Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(ranked -> ranked.chunk().getChunkIndex()))
                .limit(boundedLimit)
                .map(RankedChunk::chunk)
                .toList();
    }

    private int matchScore(WbResearchChunkEntity chunk, List<String> tokens) {
        String haystack = chunk.getChunkText() == null ? "" : chunk.getChunkText().toLowerCase();
        int score = 0;
        for (String token : new LinkedHashSet<>(tokens)) {
            if (haystack.contains(token)) {
                score++;
            }
        }
        return score;
    }

    private KnowledgeSnippetResponse toResponse(WbResearchChunkEntity chunk) {
        return new KnowledgeSnippetResponse(
                chunk.getSource().getId(),
                chunk.getSource().getSourceType(),
                chunk.getSource().getTitle(),
                chunk.getSource().getSourceReference(),
                chunk.getChunkIndex(),
                chunk.getChunkText(),
                chunk.getNormalizedMetadata()
        );
    }

    private record RankedChunk(WbResearchChunkEntity chunk, int score) {
    }
}
