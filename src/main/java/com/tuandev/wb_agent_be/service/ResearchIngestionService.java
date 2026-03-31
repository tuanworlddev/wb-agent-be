package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.config.ResearchIngestionProperties;
import com.tuandev.wb_agent_be.domain.dto.research.ResearchSourceListResponse;
import com.tuandev.wb_agent_be.domain.dto.research.ResearchSourceResponse;
import com.tuandev.wb_agent_be.domain.dto.research.ResearchSourceUpsertRequest;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.WbResearchChunkEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchDocumentEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchSourceEntity;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchDocumentRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ResearchIngestionService {

    private static final Pattern HTML_TITLE_PATTERN = Pattern.compile("<title>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private final WbResearchSourceRepository sourceRepository;
    private final WbResearchDocumentRepository documentRepository;
    private final WbResearchChunkRepository chunkRepository;
    private final ControlPlaneService controlPlaneService;
    private final ResearchIngestionProperties properties;

    @Transactional(readOnly = true)
    public ResearchSourceListResponse listSources(ResearchSourceType sourceType,
                                                  ResearchIngestionStatus ingestionStatus,
                                                  Boolean enabled) {
        List<WbResearchSourceEntity> items = sourceRepository.findAllByOrderByUpdatedAtDesc().stream()
                .filter(item -> sourceType == null || item.getSourceType() == sourceType)
                .filter(item -> ingestionStatus == null || item.getIngestionStatus() == ingestionStatus)
                .filter(item -> enabled == null || Objects.equals(item.getEnabled(), enabled))
                .toList();
        return new ResearchSourceListResponse(items.stream().map(this::toResponse).toList(), OffsetDateTime.now().toString());
    }

    @Transactional(readOnly = true)
    public ResearchSourceResponse getSource(Long sourceId) {
        return toResponse(getSourceOrThrow(sourceId));
    }

    @Transactional
    public UpsertSourceResult upsertSource(Long adminUserId, ResearchSourceUpsertRequest request) {
        validateUpsertRequest(request);
        validateAllowedSourceType(request.sourceType());

        OffsetDateTime now = OffsetDateTime.now();
        Optional<WbResearchSourceEntity> existing = sourceRepository.findBySourceTypeAndSourceReference(
                request.sourceType(),
                normalizedReference(request.sourceReference())
        );

        WbResearchSourceEntity entity = existing.orElseGet(WbResearchSourceEntity::new);
        boolean created = entity.getId() == null;
        if (created) {
            entity.setSourceType(request.sourceType());
            entity.setSourceReference(normalizedReference(request.sourceReference()));
            entity.setCreatedByUserId(adminUserId);
            entity.setCreatedAt(now);
            entity.setContentVersion(0L);
            entity.setIngestionStatus(Boolean.FALSE.equals(request.enabled()) ? ResearchIngestionStatus.DISABLED : ResearchIngestionStatus.REGISTERED);
        }

        entity.setTitle(normalizedTitle(request.title()));
        entity.setEnabled(request.enabled() == null || request.enabled());
        entity.setNormalizedMetadata(safeMetadata(request.metadata()));
        entity.setUpdatedByUserId(adminUserId);
        entity.setUpdatedAt(now);
        if (!entity.getEnabled()) {
            entity.setIngestionStatus(ResearchIngestionStatus.DISABLED);
        } else if (entity.getIngestionStatus() == ResearchIngestionStatus.DISABLED) {
            entity.setIngestionStatus(ResearchIngestionStatus.REGISTERED);
        }

        return new UpsertSourceResult(created, toResponse(sourceRepository.save(entity)));
    }

    @Transactional
    public ResearchSourceResponse updateSource(Long adminUserId, Long sourceId, ResearchSourceUpsertRequest request) {
        validateUpsertRequest(request);
        validateAllowedSourceType(request.sourceType());

        WbResearchSourceEntity source = getSourceOrThrow(sourceId);
        String normalizedReference = normalizedReference(request.sourceReference());
        sourceRepository.findBySourceTypeAndSourceReference(request.sourceType(), normalizedReference)
                .filter(existing -> !existing.getId().equals(sourceId))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "An identical research source already exists");
                });

        validateReference(request.sourceType(), normalizedReference);
        source.setSourceType(request.sourceType());
        source.setSourceReference(normalizedReference);
        source.setTitle(normalizedTitle(request.title()));
        source.setEnabled(request.enabled() == null || request.enabled());
        source.setNormalizedMetadata(safeMetadata(request.metadata()));
        source.setUpdatedByUserId(adminUserId);
        source.setUpdatedAt(OffsetDateTime.now());
        source.setIngestionStatus(Boolean.TRUE.equals(source.getEnabled()) ? ResearchIngestionStatus.REGISTERED : ResearchIngestionStatus.DISABLED);
        source.setLastError(null);
        return toResponse(sourceRepository.save(source));
    }

    @Transactional
    public ResearchSourceResponse ingestSource(Long adminUserId, Long sourceId) {
        requireResearchIngestionEnabled();

        WbResearchSourceEntity source = getSourceOrThrow(sourceId);
        validateAllowedSourceType(source.getSourceType());
        if (!Boolean.TRUE.equals(source.getEnabled())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Disabled sources cannot be ingested");
        }

        OffsetDateTime now = OffsetDateTime.now();
        source.setIngestionStatus(ResearchIngestionStatus.FETCHING);
        source.setUpdatedByUserId(adminUserId);
        source.setUpdatedAt(now);
        sourceRepository.save(source);

        try {
            FetchedContent fetched = fetchContent(source);
            source.setFetchedAt(now);

            if (Objects.equals(source.getLastContentChecksum(), fetched.contentChecksum()) && source.getDocument() != null) {
                source.setIngestionStatus(ResearchIngestionStatus.UNCHANGED);
                source.setLastError(null);
                source.setNormalizedMetadata(fetched.sourceMetadata());
                source.setUpdatedByUserId(adminUserId);
                source.setUpdatedAt(OffsetDateTime.now());
                return toResponse(sourceRepository.save(source));
            }

            OffsetDateTime indexedAt = OffsetDateTime.now();
            long nextVersion = source.getContentVersion() == null ? 1L : source.getContentVersion() + 1L;

            source.setLastContentChecksum(fetched.contentChecksum());
            source.setContentVersion(nextVersion);
            source.setIndexedAt(indexedAt);
            source.setIngestionStatus(ResearchIngestionStatus.INDEXED);
            source.setLastError(null);
            source.setNormalizedMetadata(fetched.sourceMetadata());
            source.setUpdatedByUserId(adminUserId);
            source.setUpdatedAt(indexedAt);
            if (source.getTitle() == null || source.getTitle().isBlank()) {
                source.setTitle(fetched.title());
            }
            sourceRepository.save(source);

            WbResearchDocumentEntity document = documentRepository.findBySource_Id(source.getId()).orElseGet(WbResearchDocumentEntity::new);
            document.setSource(source);
            document.setContentChecksum(fetched.contentChecksum());
            document.setContentVersion(nextVersion);
            document.setParsedText(fetched.normalizedText());
            document.setNormalizedMetadata(fetched.documentMetadata());
            document.setIndexedAt(indexedAt);
            document.setUpdatedAt(indexedAt);
            if (document.getCreatedAt() == null) {
                document.setCreatedAt(indexedAt);
            }
            source.setDocument(document);
            document = documentRepository.saveAndFlush(document);

            chunkRepository.deleteAllBySource_Id(source.getId());
            List<WbResearchChunkEntity> chunks = buildChunks(source, document, fetched.normalizedText(), indexedAt);
            chunkRepository.saveAll(chunks);
            return toResponse(sourceRepository.save(source));
        } catch (ResponseStatusException ex) {
            markFailed(source, adminUserId, ex.getReason());
            throw ex;
        } catch (Exception ex) {
            markFailed(source, adminUserId, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Research ingestion failed");
        }
    }

    @Transactional
    public ResearchSourceResponse ingestSourceAsSystem(Long sourceId) {
        return ingestSource(null, sourceId);
    }

    @Transactional
    public void disableSource(Long adminUserId, Long sourceId) {
        WbResearchSourceEntity source = getSourceOrThrow(sourceId);
        source.setEnabled(false);
        source.setIngestionStatus(ResearchIngestionStatus.DISABLED);
        source.setUpdatedByUserId(adminUserId);
        source.setUpdatedAt(OffsetDateTime.now());
        sourceRepository.save(source);
    }

    private void validateUpsertRequest(ResearchSourceUpsertRequest request) {
        if (request == null || request.sourceType() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Source type is required");
        }
        if (request.sourceReference() == null || request.sourceReference().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Source reference is required");
        }
        validateReference(request.sourceType(), request.sourceReference());
    }

    private void validateAllowedSourceType(ResearchSourceType sourceType) {
        if (!controlPlaneService.isResearchSourceAllowed(sourceType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Research source type is not allowed by policy");
        }
    }

    private void requireResearchIngestionEnabled() {
        if (!controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Research ingestion is disabled by feature flag");
        }
    }

    private void validateReference(ResearchSourceType sourceType, String sourceReference) {
        String normalized = normalizedReference(sourceReference);
        switch (sourceType) {
            case INTERNAL_DOCUMENT -> resolveInternalDocument(normalized);
            case WB_OFFICIAL_DOC -> validateRemoteUri(normalized, true);
            case APPROVED_COMPETITOR_PAGE, WB_PUBLIC_PRODUCT_PAGE -> validateRemoteUri(normalized, true);
            case APPROVED_MARKET_REFERENCE -> validateRemoteUri(normalized, false);
        }
    }

    private URI validateRemoteUri(String sourceReference, boolean requireWildberriesHost) {
        try {
            URI uri = URI.create(sourceReference);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!"https".equals(scheme) && !"http".equals(scheme)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only http/https references are allowed");
            }
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (requireWildberriesHost && !host.endsWith("wildberries.ru")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This source type must point to a Wildberries host");
            }
            return uri;
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid source reference");
        }
    }

    private Path resolveInternalDocument(String sourceReference) {
        Path root = Paths.get(properties.getInternalDocumentRoot()).toAbsolutePath().normalize();
        Path target = root.resolve(sourceReference).normalize();
        if (!target.startsWith(root) || !Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Internal document reference is outside the allowed root or does not exist");
        }
        return target;
    }

    private FetchedContent fetchContent(WbResearchSourceEntity source) {
        return switch (source.getSourceType()) {
            case INTERNAL_DOCUMENT -> fetchInternalDocument(source);
            case WB_OFFICIAL_DOC, APPROVED_COMPETITOR_PAGE, APPROVED_MARKET_REFERENCE, WB_PUBLIC_PRODUCT_PAGE -> fetchRemoteDocument(source);
        };
    }

    private FetchedContent fetchInternalDocument(WbResearchSourceEntity source) {
        Path path = resolveInternalDocument(source.getSourceReference());
        try {
            String raw = Files.readString(path, StandardCharsets.UTF_8);
            String normalizedText = normalizeText(raw);
            if (normalizedText.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document did not contain ingestible text");
            }
            Map<String, Object> sourceMetadata = new LinkedHashMap<>(safeMetadata(source.getNormalizedMetadata()));
            sourceMetadata.put("source_kind", "internal_document");
            sourceMetadata.put("path", source.getSourceReference());
            sourceMetadata.put("file_name", path.getFileName().toString());
            sourceMetadata.put("word_count", wordCount(normalizedText));
            sourceMetadata.put("content_length", normalizedText.length());

            return new FetchedContent(
                    normalizedTitle(source.getTitle()) == null ? path.getFileName().toString() : source.getTitle(),
                    normalizedText,
                    sha256(normalizedText),
                    sourceMetadata,
                    Map.of(
                            "word_count", wordCount(normalizedText),
                            "content_length", normalizedText.length(),
                            "source_kind", "internal_document"
                    )
            );
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Unable to read internal document");
        }
    }

    private FetchedContent fetchRemoteDocument(WbResearchSourceEntity source) {
        URI uri = validateRemoteUri(source.getSourceReference(), source.getSourceType() != ResearchSourceType.APPROVED_MARKET_REFERENCE);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(properties.getTimeout())
                .header("User-Agent", properties.getUserAgent())
                .build();

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(properties.getTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Remote source returned non-success status");
            }

            String contentType = response.headers().firstValue("content-type").orElse("text/html");
            String body = response.body() == null ? "" : response.body();
            String title = extractTitle(body);
            String normalizedText = contentType.toLowerCase(Locale.ROOT).contains("html") ? stripHtml(body) : normalizeText(body);
            if (normalizedText.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Remote source did not contain ingestible text");
            }

            Map<String, Object> sourceMetadata = new LinkedHashMap<>(safeMetadata(source.getNormalizedMetadata()));
            sourceMetadata.put("source_kind", "remote_document");
            sourceMetadata.put("url", source.getSourceReference());
            sourceMetadata.put("host", uri.getHost());
            sourceMetadata.put("content_type", contentType);
            sourceMetadata.put("http_status", response.statusCode());
            sourceMetadata.put("word_count", wordCount(normalizedText));
            sourceMetadata.put("content_length", normalizedText.length());

            return new FetchedContent(
                    normalizedTitle(source.getTitle()) == null ? title : source.getTitle(),
                    normalizedText,
                    sha256(normalizedText),
                    sourceMetadata,
                    Map.of(
                            "word_count", wordCount(normalizedText),
                            "content_length", normalizedText.length(),
                            "source_kind", "remote_document",
                            "content_type", contentType
                    )
            );
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Remote source fetch failed");
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Remote source fetch failed");
        }
    }

    private List<WbResearchChunkEntity> buildChunks(WbResearchSourceEntity source,
                                                    WbResearchDocumentEntity document,
                                                    String normalizedText,
                                                    OffsetDateTime now) {
        List<WbResearchChunkEntity> chunks = new ArrayList<>();
        int start = 0;
        int chunkIndex = 0;
        int chunkSize = properties.getChunkSize();
        int step = Math.max(1, chunkSize - properties.getChunkOverlap());

        while (start < normalizedText.length() && chunkIndex < properties.getMaxChunksPerDocument()) {
            int end = Math.min(normalizedText.length(), start + chunkSize);
            String chunkText = normalizedText.substring(start, end).trim();
            if (!chunkText.isBlank()) {
                WbResearchChunkEntity chunk = new WbResearchChunkEntity();
                chunk.setSource(source);
                chunk.setDocument(document);
                chunk.setChunkIndex(chunkIndex);
                chunk.setChunkText(chunkText);
                chunk.setContentChecksum(sha256(chunkText));
                chunk.setNormalizedMetadata(Map.of(
                        "start_offset", start,
                        "end_offset", end,
                        "word_count", wordCount(chunkText)
                ));
                chunk.setCreatedAt(now);
                chunk.setUpdatedAt(now);
                chunks.add(chunk);
                chunkIndex++;
            }
            start += step;
        }
        return chunks;
    }

    private void markFailed(WbResearchSourceEntity source, Long adminUserId, String message) {
        source.setIngestionStatus(ResearchIngestionStatus.FAILED);
        source.setLastError(sanitizeError(message));
        source.setUpdatedByUserId(adminUserId);
        source.setUpdatedAt(OffsetDateTime.now());
        sourceRepository.save(source);
    }

    private WbResearchSourceEntity getSourceOrThrow(Long sourceId) {
        return sourceRepository.findById(sourceId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Research source not found"));
    }

    private ResearchSourceResponse toResponse(WbResearchSourceEntity source) {
        return new ResearchSourceResponse(
                source.getId(),
                source.getSourceType(),
                source.getSourceReference(),
                source.getTitle(),
                Boolean.TRUE.equals(source.getEnabled()),
                source.getIngestionStatus(),
                source.getLastContentChecksum(),
                source.getContentVersion(),
                chunkRepository.countBySource_Id(source.getId()),
                source.getFetchedAt() == null ? null : source.getFetchedAt().toString(),
                source.getIndexedAt() == null ? null : source.getIndexedAt().toString(),
                source.getLastError(),
                source.getNormalizedMetadata(),
                source.getCreatedByUserId(),
                source.getUpdatedByUserId(),
                source.getCreatedAt() == null ? null : source.getCreatedAt().toString(),
                source.getUpdatedAt() == null ? null : source.getUpdatedAt().toString()
        );
    }

    private String normalizedReference(String value) {
        return value == null ? null : value.trim();
    }

    private String normalizedTitle(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isBlank() ? null : trimmed;
    }

    private Map<String, Object> safeMetadata(Map<String, Object> metadata) {
        return metadata == null ? new LinkedHashMap<>() : new LinkedHashMap<>(metadata);
    }

    private String normalizeText(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("\u00A0", " ")
                .replaceAll("\\r", "\n")
                .replaceAll("\\t", " ")
                .replaceAll("(?m)[ ]{2,}", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private String stripHtml(String raw) {
        if (raw == null) {
            return "";
        }
        String withoutScripts = raw.replaceAll("(?is)<script.*?>.*?</script>", " ")
                .replaceAll("(?is)<style.*?>.*?</style>", " ");
        String withoutTags = withoutScripts.replaceAll("(?is)<[^>]+>", " ");
        return normalizeText(withoutTags.replaceAll("&nbsp;", " ").replaceAll("&amp;", "&"));
    }

    private String extractTitle(String raw) {
        if (raw == null) {
            return "Untitled source";
        }
        Matcher matcher = HTML_TITLE_PATTERN.matcher(raw);
        if (matcher.find()) {
            return normalizeText(matcher.group(1));
        }
        return "Untitled source";
    }

    private int wordCount(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        return value.trim().split("\\s+").length;
    }

    private String sanitizeError(String value) {
        if (value == null || value.isBlank()) {
            return "Unknown ingestion failure";
        }
        return value.length() <= 500 ? value : value.substring(0, 500);
    }

    private String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte value : bytes) {
                builder.append(String.format("%02x", value));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    public record UpsertSourceResult(boolean created, ResearchSourceResponse response) {
    }

    private record FetchedContent(String title,
                                  String normalizedText,
                                  String contentChecksum,
                                  Map<String, Object> sourceMetadata,
                                  Map<String, Object> documentMetadata) {
    }
}
