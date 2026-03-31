package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.util.List;

@Entity
@Table(
        name = "wb_card_size",
        uniqueConstraints = @UniqueConstraint(name = "uq_wb_card_size_card_chrt", columnNames = {"card_id", "chrt_id"})
)
@Getter
@Setter
public class WbCardSizeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chrt_id", nullable = false)
    private Long chrtId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", nullable = false)
    private WbCardEntity card;

    @Column(name = "tech_size")
    private String techSize;

    @Column(name = "wb_size")
    private String wbSize;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skus", columnDefinition = "jsonb")
    private List<String> skus;
}
