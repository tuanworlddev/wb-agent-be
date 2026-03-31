package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(
        name = "wb_analytics_product_history",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_analytics_history_shop_nm_level_date",
                columnNames = {"shop_id", "nm_id", "aggregation_level", "bucket_date"}
        )
)
@Getter
@Setter
public class WbAnalyticsProductHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id")
    private WbCardEntity card;

    @Column(name = "nm_id", nullable = false)
    private Long nmId;

    @Column(name = "title")
    private String title;

    @Column(name = "vendor_code")
    private String vendorCode;

    @Column(name = "brand_name")
    private String brandName;

    @Column(name = "subject_id")
    private Integer subjectId;

    @Column(name = "subject_name")
    private String subjectName;

    @Enumerated(EnumType.STRING)
    @Column(name = "aggregation_level", nullable = false)
    private AnalyticsAggregationLevel aggregationLevel;

    @Column(name = "bucket_date", nullable = false)
    private LocalDate bucketDate;

    @Column(name = "currency", length = 16)
    private String currency;

    @Column(name = "open_count")
    private Long openCount;

    @Column(name = "cart_count")
    private Long cartCount;

    @Column(name = "order_count")
    private Long orderCount;

    @Column(name = "order_sum")
    private Long orderSum;

    @Column(name = "buyout_count")
    private Long buyoutCount;

    @Column(name = "buyout_sum")
    private Long buyoutSum;

    @Column(name = "buyout_percent")
    private Integer buyoutPercent;

    @Column(name = "add_to_cart_conversion")
    private Integer addToCartConversion;

    @Column(name = "cart_to_order_conversion")
    private Integer cartToOrderConversion;

    @Column(name = "add_to_wishlist_count")
    private Long addToWishlistCount;

    @Column(name = "synced_at", nullable = false)
    private OffsetDateTime syncedAt;
}
