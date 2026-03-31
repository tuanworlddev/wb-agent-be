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
import java.util.Map;

@Entity
@Table(
        name = "wb_competitor_change_log",
        indexes = {
                @Index(name = "idx_wb_comp_change_shop_observed", columnList = "shop_id, observed_at"),
                @Index(name = "idx_wb_comp_change_shop_type_observed", columnList = "shop_id, change_type, observed_at"),
                @Index(name = "idx_wb_comp_change_shop_seller_nm", columnList = "shop_id, seller_nm_id, observed_at")
        }
)
@Getter
@Setter
public class WbCompetitorChangeLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competitor_target_id", nullable = false)
    private WbCompetitorTargetEntity competitorTarget;

    @Column(name = "seller_nm_id", nullable = false)
    private Long sellerNmId;

    @Column(name = "competitor_nm_id", nullable = false)
    private Long competitorNmId;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_type", nullable = false, length = 32)
    private CompetitorChangeType changeType;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_direction", nullable = false, length = 32)
    private CompetitorChangeDirection changeDirection;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_value", columnDefinition = "jsonb")
    private Map<String, Object> beforeValue;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_value", columnDefinition = "jsonb")
    private Map<String, Object> afterValue;

    @Column(name = "summary", nullable = false, columnDefinition = "TEXT")
    private String summary;

    @Column(name = "observed_at", nullable = false)
    private OffsetDateTime observedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
