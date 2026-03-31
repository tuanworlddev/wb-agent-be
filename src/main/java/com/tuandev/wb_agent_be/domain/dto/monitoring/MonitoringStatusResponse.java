package com.tuandev.wb_agent_be.domain.dto.monitoring;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.entity.MonitoringStatus;

import java.util.List;
import java.util.Map;

public record MonitoringStatusResponse(
        Long shopId,
        MonitoringStatus status,
        @JsonProperty("lastMonitoredAt") String lastMonitoredAt,
        @JsonProperty("nextExpectedRunAt") String nextExpectedRunAt,
        @JsonProperty("cooldownUntil") String cooldownUntil,
        @JsonProperty("staleDomains") List<String> staleDomains,
        @JsonProperty("latestDetectedSignalChanges") List<Map<String, Object>> latestDetectedSignalChanges,
        @JsonProperty("latestSummary") Map<String, Object> latestSummary,
        @JsonProperty("lastTriggeredActions") List<Map<String, Object>> lastTriggeredActions,
        @JsonProperty("syncOverview") SyncOverviewResponse syncOverview
) {
}
