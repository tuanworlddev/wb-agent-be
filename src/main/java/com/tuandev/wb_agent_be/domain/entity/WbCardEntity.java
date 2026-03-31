package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Entity
@Table(
        name = "wb_card",
        uniqueConstraints = @UniqueConstraint(name = "uq_wb_card_shop_nm", columnNames = {"shop_id", "nm_id"})
)
@Getter
@Setter
public class WbCardEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nm_id", nullable = false)
    private Long nmId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @Column(name = "imt_id", nullable = false)
    private Long imtId;

    @Column(name = "nm_uuid")
    private String nmUuid;

    @Column(name = "vendor_code")
    private String vendorCode;

    @Column(name = "brand")
    private String brand;

    @Column(name = "title", length = 500)
    private String title;

    @Column(name = "subject_id")
    private Integer subjectId;

    @Column(name = "subject_name")
    private String subjectName;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "dimension_length")
    private Integer dimensionLength;

    @Column(name = "dimension_width")
    private Integer dimensionWidth;

    @Column(name = "dimension_height")
    private Integer dimensionHeight;

    @Column(name = "weight_brutto")
    private Double weightBrutto;

    @Column(name = "dimension_is_valid")
    private Boolean dimensionIsValid;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "photos", columnDefinition = "jsonb")
    private List<Map<String, Object>> photos;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "characteristics", columnDefinition = "jsonb")
    private List<Map<String, Object>> characteristics;

    @Column(name = "created_at")
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @Column(name = "synced_at")
    private OffsetDateTime syncedAt;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @OneToMany(mappedBy = "card", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<WbCardSizeEntity> sizes = new ArrayList<>();

    public void addSize(WbCardSizeEntity size) {
        sizes.add(size);
        size.setCard(this);
    }

    public void removeSize(WbCardSizeEntity size) {
        sizes.remove(size);
        size.setCard(null);
    }
}
