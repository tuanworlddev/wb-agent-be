package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.time.LocalDate;

@Entity
@Table(name = "wb_sync_state")
@IdClass(WbSyncStateId.class)
@Getter
@Setter
public class WbSyncStateEntity {

    @Id
    @Column(name = "shop_id")
    private Long shopId;

    @Id
    @Column(name = "sync_name")
    private String syncName;

    @Column(name = "cursor_updated_at")
    private OffsetDateTime cursorUpdatedAt;

    @Column(name = "cursor_nm_id")
    private Long cursorNmId;

    @Column(name = "cursor_offset")
    private Integer cursorOffset;

    @Column(name = "window_start_date")
    private LocalDate windowStartDate;

    @Column(name = "window_end_date")
    private LocalDate windowEndDate;

    @Column(name = "comparison_window_start_date")
    private LocalDate comparisonWindowStartDate;

    @Column(name = "comparison_window_end_date")
    private LocalDate comparisonWindowEndDate;

    @Column(name = "last_successful_sync_at")
    private OffsetDateTime lastSuccessfulSyncAt;

    @Column(name = "last_attempt_at")
    private OffsetDateTime lastAttemptAt;

    @Column(name = "next_scheduled_at")
    private OffsetDateTime nextScheduledAt;

    @Column(name = "stale_after_at")
    private OffsetDateTime staleAfterAt;

    @Column(name = "failure_count")
    private Integer failureCount = 0;

    @Column(name = "status")
    @Enumerated(EnumType.STRING)
    private SyncStatus status;
}
