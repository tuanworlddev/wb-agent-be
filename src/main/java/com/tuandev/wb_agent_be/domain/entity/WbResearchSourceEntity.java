package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Entity
@Table(
        name = "wb_research_source",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_research_source_type_reference",
                columnNames = {"source_type", "source_reference"}
        ),
        indexes = {
                @Index(name = "idx_wb_research_source_status_updated", columnList = "ingestion_status, updated_at"),
                @Index(name = "idx_wb_research_source_type_enabled", columnList = "source_type, enabled, updated_at")
        }
)
@Getter
@Setter
public class WbResearchSourceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 64)
    private ResearchSourceType sourceType;

    @Column(name = "source_reference", nullable = false, length = 1024)
    private String sourceReference;

    @Column(name = "title", length = 500)
    private String title;

    @Column(name = "enabled", nullable = false)
    private Boolean enabled;

    @Enumerated(EnumType.STRING)
    @Column(name = "ingestion_status", nullable = false, length = 32)
    private ResearchIngestionStatus ingestionStatus;

    @Column(name = "last_content_checksum", length = 128)
    private String lastContentChecksum;

    @Column(name = "content_version", nullable = false)
    private Long contentVersion;

    @Column(name = "fetched_at")
    private OffsetDateTime fetchedAt;

    @Column(name = "indexed_at")
    private OffsetDateTime indexedAt;

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "normalized_metadata", columnDefinition = "jsonb")
    private Map<String, Object> normalizedMetadata;

    @Column(name = "created_by_user_id", nullable = false)
    private Long createdByUserId;

    @Column(name = "updated_by_user_id")
    private Long updatedByUserId;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @OneToOne(mappedBy = "source", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private WbResearchDocumentEntity document;

    @OneToMany(mappedBy = "source", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<WbResearchChunkEntity> chunks = new ArrayList<>();
}
