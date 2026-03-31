package com.tuandev.wb_agent_be.domain.dto.sync;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;

public record SyncOverviewResponse(
        Long shopId,
        boolean initialSyncComplete,
        @JsonProperty("initialSyncPhase") String initialSyncPhase,
        SyncDetail cards,
        SyncDetail inventory,
        SyncDetail analytics
) {

    public record SyncDetail(
            String syncName,
            SyncStatus status,
            @JsonProperty("lastSuccessfulSyncAt") String lastSuccessfulSyncAt,
            @JsonProperty("lastAttemptAt") String lastAttemptAt,
            @JsonProperty("nextScheduledAt") String nextScheduledAt,
            @JsonProperty("staleAfterAt") String staleAfterAt,
            @JsonProperty("failureCount") int failureCount,
            boolean stale,
            boolean neverSynced,
            boolean syncing
    ) {
    }
}
