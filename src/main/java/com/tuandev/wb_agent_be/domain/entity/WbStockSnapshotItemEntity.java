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
        name = "wb_stock_snapshot_item",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_stock_snapshot_item_sync_warehouse_size",
                columnNames = {"sync_log_id", "warehouse_id", "card_size_id"}
        ),
        indexes = {
                @Index(name = "idx_wb_stock_snapshot_item_shop_chrt", columnList = "shop_id, chrt_id"),
                @Index(name = "idx_wb_stock_snapshot_item_sync", columnList = "sync_log_id"),
                @Index(name = "idx_wb_stock_snapshot_item_shop_captured", columnList = "shop_id, captured_at")
        }
)
@Getter
@Setter
public class WbStockSnapshotItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sync_log_id", nullable = false)
    private WbSyncLogEntity syncLog;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "warehouse_id", nullable = false)
    private WbWarehouseEntity warehouse;

    @Column(name = "card_id", nullable = false)
    private Long cardId;

    @Column(name = "card_size_id", nullable = false)
    private Long cardSizeId;

    @Column(name = "nm_id", nullable = false)
    private Long nmId;

    @Column(name = "chrt_id", nullable = false)
    private Long chrtId;

    @Column(name = "amount", nullable = false)
    private Integer amount;

    @Column(name = "captured_at", nullable = false)
    private OffsetDateTime capturedAt;
}
