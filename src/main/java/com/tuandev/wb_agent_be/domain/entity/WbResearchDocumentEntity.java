package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;

@Entity
@Table(
        name = "wb_research_document",
        uniqueConstraints = @UniqueConstraint(name = "uq_wb_research_document_source", columnNames = "source_id"),
        indexes = @Index(name = "idx_wb_research_document_indexed", columnList = "indexed_at")
)
@Getter
@Setter
public class WbResearchDocumentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_id", nullable = false)
    private WbResearchSourceEntity source;

    @Column(name = "content_checksum", nullable = false, length = 128)
    private String contentChecksum;

    @Column(name = "content_version", nullable = false)
    private Long contentVersion;

    @Column(name = "parsed_text", nullable = false, columnDefinition = "text")
    private String parsedText;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "normalized_metadata", columnDefinition = "jsonb")
    private Map<String, Object> normalizedMetadata;

    @Column(name = "indexed_at", nullable = false)
    private OffsetDateTime indexedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
