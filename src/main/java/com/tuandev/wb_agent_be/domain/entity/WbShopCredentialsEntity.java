package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;

@Entity
@Table(name = "wb_shop_credentials")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WbShopCredentialsEntity {
    @Id
    private Long shopId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "shop_id")
    private WbShopEntity shop;

    @Column(name = "wb_api_key_encrypted", nullable = false, columnDefinition = "TEXT")
    private String wbApiKeyEncrypted;

    @Column(name = "wb_api_key_masked", nullable = false, length = 64)
    private String wbApiKeyMasked;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
