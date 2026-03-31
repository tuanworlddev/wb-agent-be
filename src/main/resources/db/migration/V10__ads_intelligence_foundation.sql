CREATE TABLE wb_ads_intelligence
(
    id                 BIGSERIAL PRIMARY KEY,
    shop_id            BIGINT       NOT NULL REFERENCES wb_shop (shop_id) ON DELETE CASCADE,
    card_id            BIGINT       NOT NULL REFERENCES wb_card (id) ON DELETE CASCADE,
    nm_id              BIGINT       NOT NULL,
    product_title      VARCHAR(500) NOT NULL,
    card_active        BOOLEAN      NOT NULL,
    candidate_type     VARCHAR(64)  NOT NULL,
    readiness_level    VARCHAR(16)  NOT NULL,
    score              INTEGER      NOT NULL,
    reason_summary     TEXT         NOT NULL,
    suggested_action   TEXT         NOT NULL,
    selected_start_date DATE,
    selected_end_date   DATE,
    supporting_signals JSONB,
    created_at         TIMESTAMPTZ  NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_wb_ads_intelligence_shop_nm UNIQUE (shop_id, nm_id),
    CONSTRAINT chk_wb_ads_intelligence_candidate_type CHECK (candidate_type IN (
        'READY_TO_PROMOTE',
        'WARM_UP_CANDIDATE',
        'DO_NOT_PROMOTE_LOW_STOCK',
        'DO_NOT_PROMOTE_WEAK_CONVERSION',
        'FIX_LISTING_BEFORE_ADS',
        'SEASONAL_TEST_CANDIDATE'
    )),
    CONSTRAINT chk_wb_ads_intelligence_readiness_level CHECK (readiness_level IN (
        'HIGH',
        'MEDIUM',
        'LOW',
        'BLOCKED'
    )),
    CONSTRAINT chk_wb_ads_intelligence_score CHECK (score >= 0 AND score <= 100)
);

CREATE INDEX idx_wb_ads_intelligence_shop_score
    ON wb_ads_intelligence (shop_id, score DESC);

CREATE INDEX idx_wb_ads_intelligence_shop_type_score
    ON wb_ads_intelligence (shop_id, candidate_type, score DESC);

CREATE INDEX idx_wb_ads_intelligence_shop_readiness_score
    ON wb_ads_intelligence (shop_id, readiness_level, score DESC);

CREATE INDEX idx_wb_ads_intelligence_shop_active_score
    ON wb_ads_intelligence (shop_id, card_active, score DESC);

CREATE INDEX idx_wb_ads_intelligence_shop_updated
    ON wb_ads_intelligence (shop_id, updated_at DESC);
