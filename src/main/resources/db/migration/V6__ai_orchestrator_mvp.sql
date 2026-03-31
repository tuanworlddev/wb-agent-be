CREATE TABLE wb_ai_analysis_request (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    intent VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    window_days INT,
    item_limit INT,
    filters_json JSONB,
    context_json JSONB NOT NULL,
    error_message TEXT,
    requested_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_wb_ai_analysis_request_intent CHECK (
        intent IN ('INVENTORY_HEALTH', 'SLOW_MOVERS', 'AD_CANDIDATES', 'SEASONAL_OPPORTUNITIES')
    ),
    CONSTRAINT chk_wb_ai_analysis_request_status CHECK (
        status IN ('PENDING', 'COMPLETED', 'FAILED')
    ),
    CONSTRAINT chk_wb_ai_analysis_request_window_days CHECK (
        window_days IS NULL OR window_days BETWEEN 1 AND 90
    ),
    CONSTRAINT chk_wb_ai_analysis_request_item_limit CHECK (
        item_limit IS NULL OR item_limit BETWEEN 1 AND 25
    )
);

CREATE INDEX idx_wb_ai_analysis_request_shop_requested
    ON wb_ai_analysis_request(shop_id, requested_at DESC);
CREATE INDEX idx_wb_ai_analysis_request_shop_intent
    ON wb_ai_analysis_request(shop_id, intent, requested_at DESC);

CREATE TABLE wb_ai_recommendation (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    analysis_request_id BIGINT NOT NULL UNIQUE REFERENCES wb_ai_analysis_request(id) ON DELETE CASCADE,
    shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    model_name VARCHAR(128) NOT NULL,
    summary TEXT NOT NULL,
    key_findings JSONB NOT NULL,
    reasons JSONB NOT NULL,
    suggested_actions JSONB NOT NULL,
    risk_level VARCHAR(16) NOT NULL,
    raw_response JSONB,
    generated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_wb_ai_recommendation_risk_level CHECK (
        risk_level IN ('LOW', 'MEDIUM', 'HIGH')
    )
);

CREATE INDEX idx_wb_ai_recommendation_shop_generated
    ON wb_ai_recommendation(shop_id, generated_at DESC);
