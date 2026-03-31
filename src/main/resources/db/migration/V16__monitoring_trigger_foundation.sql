CREATE TABLE wb_monitoring_state (
    shop_id BIGINT PRIMARY KEY REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    last_monitored_at TIMESTAMPTZ,
    last_signal_hash VARCHAR(128),
    cooldown_until TIMESTAMPTZ,
    status VARCHAR(32) NOT NULL,
    latest_summary JSONB,
    latest_detected_signal_changes JSONB,
    latest_triggered_actions JSONB,
    last_error TEXT,
    next_expected_run_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_wb_monitoring_state_next_run ON wb_monitoring_state (next_expected_run_at);

CREATE TABLE wb_competitor_change_log (
    id BIGSERIAL PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    competitor_target_id BIGINT NOT NULL REFERENCES wb_competitor_target(id) ON DELETE CASCADE,
    seller_nm_id BIGINT NOT NULL,
    competitor_nm_id BIGINT NOT NULL,
    change_type VARCHAR(32) NOT NULL,
    change_direction VARCHAR(32) NOT NULL,
    before_value JSONB,
    after_value JSONB,
    summary TEXT NOT NULL,
    observed_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_wb_competitor_change_shop_observed
    ON wb_competitor_change_log (shop_id, observed_at DESC);

CREATE INDEX idx_wb_competitor_change_shop_type_observed
    ON wb_competitor_change_log (shop_id, change_type, observed_at DESC);

CREATE INDEX idx_wb_competitor_change_shop_seller_nm
    ON wb_competitor_change_log (shop_id, seller_nm_id, observed_at DESC);
