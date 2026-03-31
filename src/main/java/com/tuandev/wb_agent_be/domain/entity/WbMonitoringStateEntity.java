package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

@Entity
@Table(name = "wb_monitoring_state")
@Getter
@Setter
public class WbMonitoringStateEntity {

    @Id
    @Column(name = "shop_id")
    private Long shopId;

    @Column(name = "last_monitored_at")
    private OffsetDateTime lastMonitoredAt;

    @Column(name = "last_signal_hash", length = 128)
    private String lastSignalHash;

    @Column(name = "cooldown_until")
    private OffsetDateTime cooldownUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private MonitoringStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "latest_summary", columnDefinition = "jsonb")
    private Map<String, Object> latestSummary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "latest_detected_signal_changes", columnDefinition = "jsonb")
    private List<Map<String, Object>> latestDetectedSignalChanges;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "latest_triggered_actions", columnDefinition = "jsonb")
    private List<Map<String, Object>> latestTriggeredActions;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "next_expected_run_at")
    private OffsetDateTime nextExpectedRunAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
