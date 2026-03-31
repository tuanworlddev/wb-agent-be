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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Entity
@Table(
        name = "wb_analytics_product_snapshot",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_analytics_snapshot_shop_nm_window",
                columnNames = {
                        "shop_id",
                        "nm_id",
                        "selected_start_date",
                        "selected_end_date",
                        "past_start_date",
                        "past_end_date"
                }
        )
)
@Getter
@Setter
public class WbAnalyticsProductSnapshotEntity {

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

    @Column(name = "currency", length = 16)
    private String currency;

    @Column(name = "selected_start_date", nullable = false)
    private LocalDate selectedStartDate;

    @Column(name = "selected_end_date", nullable = false)
    private LocalDate selectedEndDate;

    @Column(name = "past_start_date")
    private LocalDate pastStartDate;

    @Column(name = "past_end_date")
    private LocalDate pastEndDate;

    @Column(name = "product_rating")
    private Double productRating;

    @Column(name = "feedback_rating")
    private Double feedbackRating;

    @Column(name = "wb_stock")
    private Integer wbStock;

    @Column(name = "mp_stock")
    private Integer mpStock;

    @Column(name = "balance_sum")
    private Long balanceSum;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags", columnDefinition = "jsonb")
    private List<Map<String, Object>> tags;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "selected_metrics", columnDefinition = "jsonb")
    private Map<String, Object> selectedMetrics;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "past_metrics", columnDefinition = "jsonb")
    private Map<String, Object> pastMetrics;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "comparison_metrics", columnDefinition = "jsonb")
    private Map<String, Object> comparisonMetrics;

    @Column(name = "selected_open_count")
    private Long selectedOpenCount;

    @Column(name = "selected_cart_count")
    private Long selectedCartCount;

    @Column(name = "selected_order_count")
    private Long selectedOrderCount;

    @Column(name = "selected_order_sum")
    private Long selectedOrderSum;

    @Column(name = "selected_buyout_count")
    private Long selectedBuyoutCount;

    @Column(name = "selected_buyout_sum")
    private Long selectedBuyoutSum;

    @Column(name = "selected_add_to_cart_percent")
    private Integer selectedAddToCartPercent;

    @Column(name = "selected_cart_to_order_percent")
    private Integer selectedCartToOrderPercent;

    @Column(name = "selected_buyout_percent")
    private Integer selectedBuyoutPercent;

    @Column(name = "past_open_count")
    private Long pastOpenCount;

    @Column(name = "past_cart_count")
    private Long pastCartCount;

    @Column(name = "past_order_count")
    private Long pastOrderCount;

    @Column(name = "past_order_sum")
    private Long pastOrderSum;

    @Column(name = "past_buyout_count")
    private Long pastBuyoutCount;

    @Column(name = "past_buyout_sum")
    private Long pastBuyoutSum;

    @Column(name = "past_add_to_cart_percent")
    private Integer pastAddToCartPercent;

    @Column(name = "past_cart_to_order_percent")
    private Integer pastCartToOrderPercent;

    @Column(name = "past_buyout_percent")
    private Integer pastBuyoutPercent;

    @Column(name = "comparison_open_count_dynamic")
    private Integer comparisonOpenCountDynamic;

    @Column(name = "comparison_cart_count_dynamic")
    private Integer comparisonCartCountDynamic;

    @Column(name = "comparison_order_count_dynamic")
    private Integer comparisonOrderCountDynamic;

    @Column(name = "comparison_order_sum_dynamic")
    private Integer comparisonOrderSumDynamic;

    @Column(name = "comparison_buyout_count_dynamic")
    private Integer comparisonBuyoutCountDynamic;

    @Column(name = "comparison_buyout_sum_dynamic")
    private Integer comparisonBuyoutSumDynamic;

    @Column(name = "synced_at", nullable = false)
    private OffsetDateTime syncedAt;
}
