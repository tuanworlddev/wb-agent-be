package com.tuandev.wb_agent_be.domain.dto.strategy;

import java.util.List;

public record StrategyListResponse(
        List<StrategyResponse> items
) {
}
