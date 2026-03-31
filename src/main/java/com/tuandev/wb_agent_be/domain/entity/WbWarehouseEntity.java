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
        name = "wb_warehouse",
        uniqueConstraints = @UniqueConstraint(name = "uq_wb_warehouse_shop_wb", columnNames = {"shop_id", "wb_warehouse_id"}),
        indexes = {
                @Index(name = "idx_wb_warehouse_shop_active", columnList = "shop_id, is_active"),
                @Index(name = "idx_wb_warehouse_shop_wb", columnList = "shop_id, wb_warehouse_id")
        }
)
@Getter
@Setter
public class WbWarehouseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @Column(name = "wb_warehouse_id", nullable = false)
    private Long wbWarehouseId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "office_id")
    private Integer officeId;

    @Column(name = "cargo_type")
    private Integer cargoType;

    @Column(name = "delivery_type")
    private Integer deliveryType;

    @Column(name = "is_deleting")
    private Boolean isDeleting;

    @Column(name = "is_processing")
    private Boolean isProcessing;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "synced_at")
    private OffsetDateTime syncedAt;
}
