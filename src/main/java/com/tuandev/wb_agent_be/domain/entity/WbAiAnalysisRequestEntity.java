package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Entity
@Table(
        name = "wb_ai_analysis_request",
        indexes = {
                @Index(name = "idx_wb_ai_analysis_request_shop_requested", columnList = "shop_id, requested_at"),
                @Index(name = "idx_wb_ai_analysis_request_shop_intent", columnList = "shop_id, intent, requested_at")
        }
)
@Getter
@Setter
public class WbAiAnalysisRequestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @Enumerated(EnumType.STRING)
    @Column(name = "intent", nullable = false, length = 64)
    private AiAnalysisIntent intent;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private AiAnalysisStatus status;

    @Column(name = "window_days")
    private Integer windowDays;

    @Column(name = "item_limit")
    private Integer itemLimit;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "filters_json", columnDefinition = "jsonb")
    private Map<String, Object> filtersJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "context_json", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> contextJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "used_research_snippets", columnDefinition = "jsonb")
    private List<Map<String, Object>> usedResearchSnippets;

    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "requested_at", nullable = false)
    private OffsetDateTime requestedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;
}
