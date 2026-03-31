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

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;

@Entity
@Table(
        name = "wb_competitor_snapshot",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_competitor_snapshot_shop_target",
                columnNames = {"shop_id", "competitor_target_id"}
        ),
        indexes = {
                @Index(name = "idx_wb_competitor_snapshot_shop_observed", columnList = "shop_id, observed_at"),
                @Index(name = "idx_wb_competitor_snapshot_shop_seller_nm", columnList = "shop_id, seller_nm_id, observed_at")
        }
)
@Getter
@Setter
public class WbCompetitorSnapshotEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seller_card_id", nullable = false)
    private WbCardEntity sellerCard;

    @Column(name = "seller_nm_id", nullable = false)
    private Long sellerNmId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competitor_target_id", nullable = false)
    private WbCompetitorTargetEntity competitorTarget;

    @Column(name = "competitor_nm_id", nullable = false)
    private Long competitorNmId;

    @Column(name = "title", length = 500)
    private String title;

    @Column(name = "price", precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "rating", precision = 4, scale = 2)
    private BigDecimal rating;

    @Column(name = "review_count")
    private Integer reviewCount;

    @Column(name = "image_count")
    private Integer imageCount;

    @Column(name = "attribute_richness")
    private Integer attributeRichness;

    @Column(name = "keyword_label", length = 255)
    private String keywordLabel;

    @Column(name = "category_label", length = 255)
    private String categoryLabel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", columnDefinition = "jsonb")
    private Map<String, Object> rawPayload;

    @Column(name = "observed_at", nullable = false)
    private OffsetDateTime observedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
