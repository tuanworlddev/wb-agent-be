CREATE TABLE wb_competitor_target
(
    id                BIGSERIAL PRIMARY KEY,
    shop_id           BIGINT        NOT NULL REFERENCES wb_shop (shop_id),
    seller_card_id    BIGINT        NOT NULL REFERENCES wb_card (id),
    seller_nm_id      BIGINT        NOT NULL,
    competitor_nm_id  BIGINT        NOT NULL,
    competitor_url    VARCHAR(500),
    keyword_label     VARCHAR(255),
    category_label    VARCHAR(255),
    is_active         BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at        TIMESTAMPTZ   NOT NULL,
    updated_at        TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_wb_competitor_target_shop_card_competitor UNIQUE (shop_id, seller_card_id, competitor_nm_id)
);

CREATE INDEX idx_wb_competitor_target_shop_active
    ON wb_competitor_target (shop_id, is_active, updated_at DESC);

CREATE INDEX idx_wb_competitor_target_shop_seller_nm
    ON wb_competitor_target (shop_id, seller_nm_id, is_active);

CREATE TABLE wb_competitor_snapshot
(
    id                     BIGSERIAL PRIMARY KEY,
    shop_id                BIGINT        NOT NULL REFERENCES wb_shop (shop_id),
    seller_card_id         BIGINT        NOT NULL REFERENCES wb_card (id),
    seller_nm_id           BIGINT        NOT NULL,
    competitor_target_id   BIGINT        NOT NULL REFERENCES wb_competitor_target (id),
    competitor_nm_id       BIGINT        NOT NULL,
    title                  VARCHAR(500),
    price                  NUMERIC(12, 2),
    rating                 NUMERIC(4, 2),
    review_count           INTEGER,
    image_count            INTEGER,
    attribute_richness     INTEGER,
    keyword_label          VARCHAR(255),
    category_label         VARCHAR(255),
    raw_payload            JSONB,
    observed_at            TIMESTAMPTZ   NOT NULL,
    created_at             TIMESTAMPTZ   NOT NULL,
    updated_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_wb_competitor_snapshot_shop_target UNIQUE (shop_id, competitor_target_id)
);

CREATE INDEX idx_wb_competitor_snapshot_shop_observed
    ON wb_competitor_snapshot (shop_id, observed_at DESC);

CREATE INDEX idx_wb_competitor_snapshot_shop_seller_nm
    ON wb_competitor_snapshot (shop_id, seller_nm_id, observed_at DESC);

CREATE TABLE wb_competitor_insight
(
    id                     BIGSERIAL PRIMARY KEY,
    shop_id                BIGINT        NOT NULL REFERENCES wb_shop (shop_id),
    card_id                BIGINT        NOT NULL REFERENCES wb_card (id),
    nm_id                  BIGINT        NOT NULL,
    product_title          VARCHAR(500)  NOT NULL,
    score                  INTEGER       NOT NULL,
    price_position         VARCHAR(32)   NOT NULL,
    content_strength       VARCHAR(32)   NOT NULL,
    image_strength         VARCHAR(32)   NOT NULL,
    review_strength        VARCHAR(32)   NOT NULL,
    gap_summary            TEXT          NOT NULL,
    suggested_improvements TEXT          NOT NULL,
    supporting_signals     JSONB,
    created_at             TIMESTAMPTZ   NOT NULL,
    updated_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_wb_competitor_insight_shop_nm UNIQUE (shop_id, nm_id),
    CONSTRAINT chk_wb_competitor_insight_score CHECK (score >= 0 AND score <= 100),
    CONSTRAINT chk_wb_competitor_insight_price_position CHECK (price_position IN ('CHEAPER', 'PARITY', 'PREMIUM', 'UNKNOWN')),
    CONSTRAINT chk_wb_competitor_insight_content_strength CHECK (content_strength IN ('WEAKER', 'PARITY', 'STRONGER', 'UNKNOWN')),
    CONSTRAINT chk_wb_competitor_insight_image_strength CHECK (image_strength IN ('WEAKER', 'PARITY', 'STRONGER', 'UNKNOWN')),
    CONSTRAINT chk_wb_competitor_insight_review_strength CHECK (review_strength IN ('WEAKER', 'PARITY', 'STRONGER', 'UNKNOWN'))
);

CREATE INDEX idx_wb_competitor_insight_shop_score
    ON wb_competitor_insight (shop_id, score DESC);

CREATE INDEX idx_wb_competitor_insight_shop_price
    ON wb_competitor_insight (shop_id, price_position, score DESC);

CREATE INDEX idx_wb_competitor_insight_shop_content
    ON wb_competitor_insight (shop_id, content_strength, score DESC);

CREATE INDEX idx_wb_competitor_insight_shop_updated
    ON wb_competitor_insight (shop_id, updated_at DESC);
