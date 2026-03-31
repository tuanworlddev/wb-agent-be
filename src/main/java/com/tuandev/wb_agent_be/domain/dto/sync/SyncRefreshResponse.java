package com.tuandev.wb_agent_be.domain.dto.sync;

import java.util.List;

public record SyncRefreshResponse(
        String scope,
        List<String> queuedSyncs,
        SyncOverviewResponse overview
) {
}
