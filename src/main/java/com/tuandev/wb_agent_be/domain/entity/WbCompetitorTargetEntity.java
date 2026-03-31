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

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "wb_competitor_target",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_competitor_target_shop_card_competitor",
                columnNames = {"shop_id", "seller_card_id", "competitor_nm_id"}
        ),
        indexes = {
                @Index(name = "idx_wb_competitor_target_shop_active", columnList = "shop_id, is_active, updated_at"),
                @Index(name = "idx_wb_competitor_target_shop_seller_nm", columnList = "shop_id, seller_nm_id, is_active")
        }
)
@Getter
@Setter
public class WbCompetitorTargetEntity {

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

    @Column(name = "competitor_nm_id", nullable = false)
    private Long competitorNmId;

    @Column(name = "competitor_url", length = 500)
    private String competitorUrl;

    @Column(name = "keyword_label", length = 255)
    private String keywordLabel;

    @Column(name = "category_label", length = 255)
    private String categoryLabel;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
