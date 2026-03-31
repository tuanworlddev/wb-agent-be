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
        name = "wb_research_chunk",
        uniqueConstraints = @UniqueConstraint(name = "uq_wb_research_chunk_document_index", columnNames = {"document_id", "chunk_index"}),
        indexes = @Index(name = "idx_wb_research_chunk_source_index", columnList = "source_id, chunk_index")
)
@Getter
@Setter
public class WbResearchChunkEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_id", nullable = false)
    private WbResearchSourceEntity source;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false)
    private WbResearchDocumentEntity document;

    @Column(name = "chunk_index", nullable = false)
    private Integer chunkIndex;

    @Column(name = "content_checksum", nullable = false, length = 128)
    private String contentChecksum;

    @Column(name = "chunk_text", nullable = false, columnDefinition = "text")
    private String chunkText;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "normalized_metadata", columnDefinition = "jsonb")
    private Map<String, Object> normalizedMetadata;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
