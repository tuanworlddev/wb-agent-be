CREATE TABLE wb_recommendation (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    analysis_request_id BIGINT NOT NULL REFERENCES wb_ai_analysis_request(id) ON DELETE CASCADE,
    ai_recommendation_id BIGINT NOT NULL REFERENCES wb_ai_recommendation(id) ON DELETE CASCADE,
    intent VARCHAR(64) NOT NULL,
    priority VARCHAR(16) NOT NULL,
    risk_level VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    title VARCHAR(255) NOT NULL,
    summary TEXT NOT NULL,
    reason TEXT NOT NULL,
    suggested_action TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_wb_recommendation_intent CHECK (
        intent IN ('INVENTORY_HEALTH', 'SLOW_MOVERS', 'AD_CANDIDATES', 'SEASONAL_OPPORTUNITIES')
    ),
    CONSTRAINT chk_wb_recommendation_priority CHECK (
        priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')
    ),
    CONSTRAINT chk_wb_recommendation_risk_level CHECK (
        risk_level IN ('LOW', 'MEDIUM', 'HIGH')
    ),
    CONSTRAINT chk_wb_recommendation_status CHECK (
        status IN ('OPEN', 'ACKNOWLEDGED', 'DISMISSED', 'COMPLETED')
    )
);

CREATE INDEX idx_wb_recommendation_shop_created
    ON wb_recommendation(shop_id, created_at DESC);

CREATE INDEX idx_wb_recommendation_shop_status_created
    ON wb_recommendation(shop_id, status, created_at DESC);

CREATE INDEX idx_wb_recommendation_shop_priority_created
    ON wb_recommendation(shop_id, priority, created_at DESC);

CREATE INDEX idx_wb_recommendation_shop_intent_created
    ON wb_recommendation(shop_id, intent, created_at DESC);
