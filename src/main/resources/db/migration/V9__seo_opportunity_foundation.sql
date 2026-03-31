CREATE TABLE wb_seo_opportunity
(
    id                           BIGSERIAL PRIMARY KEY,
    shop_id                      BIGINT      NOT NULL REFERENCES wb_shop (shop_id) ON DELETE CASCADE,
    card_id                      BIGINT      NOT NULL REFERENCES wb_card (id) ON DELETE CASCADE,
    nm_id                        BIGINT      NOT NULL,
    product_title                VARCHAR(500) NOT NULL,
    card_active                  BOOLEAN     NOT NULL,
    opportunity_type             VARCHAR(64) NOT NULL,
    score                        INTEGER     NOT NULL,
    reason_summary               TEXT        NOT NULL,
    suggested_optimization_focus TEXT        NOT NULL,
    selected_start_date          DATE,
    selected_end_date            DATE,
    signals                      JSONB,
    created_at                   TIMESTAMPTZ NOT NULL,
    updated_at                   TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_wb_seo_opportunity_shop_nm_type UNIQUE (shop_id, nm_id, opportunity_type),
    CONSTRAINT chk_wb_seo_opportunity_type CHECK (opportunity_type IN (
        'HIGH_TRAFFIC_LOW_CONVERSION',
        'IN_STOCK_WEAK_FUNNEL',
        'WEAK_LISTING_METADATA',
        'INACTIVE_BUT_DEMANDED',
        'LOW_MEDIA_RICHNESS'
    )),
    CONSTRAINT chk_wb_seo_opportunity_score CHECK (score >= 0 AND score <= 100)
);

CREATE INDEX idx_wb_seo_opportunity_shop_score
    ON wb_seo_opportunity (shop_id, score DESC);

CREATE INDEX idx_wb_seo_opportunity_shop_type_score
    ON wb_seo_opportunity (shop_id, opportunity_type, score DESC);

CREATE INDEX idx_wb_seo_opportunity_shop_active_score
    ON wb_seo_opportunity (shop_id, card_active, score DESC);

CREATE INDEX idx_wb_seo_opportunity_shop_updated
    ON wb_seo_opportunity (shop_id, updated_at DESC);
