package com.tuandev.wb_agent_be.domain.entity;

public enum AiAnalysisIntent {
    INVENTORY_HEALTH,
    SLOW_MOVERS,
    AD_CANDIDATES,
    SEASONAL_OPPORTUNITIES,
    SHOP_HEALTH_SUMMARY,
    TOP_PRIORITIES_TODAY,
    EXPLAIN_PROBLEM,
    EXPLAIN_RECOMMENDATION,
    EXPLAIN_ACTION,
    WHAT_SHOULD_I_FIX_FIRST;

    public boolean createsRecommendationItems() {
        return switch (this) {
            case INVENTORY_HEALTH, SLOW_MOVERS, AD_CANDIDATES, SEASONAL_OPPORTUNITIES -> true;
            case SHOP_HEALTH_SUMMARY,
                    TOP_PRIORITIES_TODAY,
                    EXPLAIN_PROBLEM,
                    EXPLAIN_RECOMMENDATION,
                    EXPLAIN_ACTION,
                    WHAT_SHOULD_I_FIX_FIRST -> false;
        };
    }

    public boolean isCopilotIntent() {
        return !createsRecommendationItems();
    }
}
