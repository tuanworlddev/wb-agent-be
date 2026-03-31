package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "wb_activation_token")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WbActivationTokenEntity {
    @Id
    @Column(columnDefinition = "uuid")
    private UUID tokenId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private WbUserEntity user;

    @Column(nullable = false)
    private OffsetDateTime expiresAt;
}
