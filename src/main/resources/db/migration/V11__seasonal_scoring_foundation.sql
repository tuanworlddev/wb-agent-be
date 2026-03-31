CREATE TABLE wb_seasonal_opportunity
(
    id                BIGSERIAL PRIMARY KEY,
    shop_id           BIGINT       NOT NULL REFERENCES wb_shop (shop_id) ON DELETE CASCADE,
    card_id           BIGINT       NOT NULL REFERENCES wb_card (id) ON DELETE CASCADE,
    nm_id             BIGINT       NOT NULL,
    product_title     VARCHAR(500) NOT NULL,
    card_active       BOOLEAN      NOT NULL,
    seasonal_type     VARCHAR(64)  NOT NULL,
    trend_direction   VARCHAR(16)  NOT NULL,
    score             INTEGER      NOT NULL,
    reason_summary    TEXT         NOT NULL,
    suggested_action  TEXT         NOT NULL,
    selected_start_date DATE,
    selected_end_date   DATE,
    supporting_signals JSONB,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_wb_seasonal_opportunity_shop_nm UNIQUE (shop_id, nm_id),
    CONSTRAINT chk_wb_seasonal_opportunity_type CHECK (seasonal_type IN (
        'PRE_SEASON_WARMUP',
        'IN_SEASON_PUSH',
        'IN_SEASON_BUT_STOCK_RISK',
        'IN_SEASON_BUT_WEAK_CONVERSION',
        'POST_SEASON_DEPRIORITIZE',
        'NO_CLEAR_SIGNAL'
    )),
    CONSTRAINT chk_wb_seasonal_opportunity_trend CHECK (trend_direction IN (
        'RISING',
        'FLAT',
        'FALLING'
    )),
    CONSTRAINT chk_wb_seasonal_opportunity_score CHECK (score >= 0 AND score <= 100)
);

CREATE INDEX idx_wb_seasonal_opportunity_shop_score
    ON wb_seasonal_opportunity (shop_id, score DESC);

CREATE INDEX idx_wb_seasonal_opportunity_shop_type_score
    ON wb_seasonal_opportunity (shop_id, seasonal_type, score DESC);

CREATE INDEX idx_wb_seasonal_opportunity_shop_trend_score
    ON wb_seasonal_opportunity (shop_id, trend_direction, score DESC);

CREATE INDEX idx_wb_seasonal_opportunity_shop_active_score
    ON wb_seasonal_opportunity (shop_id, card_active, score DESC);

CREATE INDEX idx_wb_seasonal_opportunity_shop_updated
    ON wb_seasonal_opportunity (shop_id, updated_at DESC);
