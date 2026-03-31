ALTER TABLE wb_sync_state
    ADD COLUMN cursor_offset INT,
    ADD COLUMN window_start_date DATE,
    ADD COLUMN window_end_date DATE,
    ADD COLUMN comparison_window_start_date DATE,
    ADD COLUMN comparison_window_end_date DATE;

CREATE TABLE wb_analytics_product_snapshot (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    card_id BIGINT REFERENCES wb_card(id) ON DELETE SET NULL,
    nm_id BIGINT NOT NULL,
    title TEXT,
    vendor_code TEXT,
    brand_name TEXT,
    subject_id INT,
    subject_name TEXT,
    currency VARCHAR(16),
    selected_start_date DATE NOT NULL,
    selected_end_date DATE NOT NULL,
    past_start_date DATE,
    past_end_date DATE,
    product_rating DOUBLE PRECISION,
    feedback_rating DOUBLE PRECISION,
    wb_stock INT,
    mp_stock INT,
    balance_sum BIGINT,
    tags JSONB,
    selected_metrics JSONB,
    past_metrics JSONB,
    comparison_metrics JSONB,
    selected_open_count BIGINT,
    selected_cart_count BIGINT,
    selected_order_count BIGINT,
    selected_order_sum BIGINT,
    selected_buyout_count BIGINT,
    selected_buyout_sum BIGINT,
    selected_add_to_cart_percent INT,
    selected_cart_to_order_percent INT,
    selected_buyout_percent INT,
    past_open_count BIGINT,
    past_cart_count BIGINT,
    past_order_count BIGINT,
    past_order_sum BIGINT,
    past_buyout_count BIGINT,
    past_buyout_sum BIGINT,
    past_add_to_cart_percent INT,
    past_cart_to_order_percent INT,
    past_buyout_percent INT,
    comparison_open_count_dynamic INT,
    comparison_cart_count_dynamic INT,
    comparison_order_count_dynamic INT,
    comparison_order_sum_dynamic INT,
    comparison_buyout_count_dynamic INT,
    comparison_buyout_sum_dynamic INT,
    synced_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_wb_analytics_snapshot_shop_nm_window UNIQUE (
        shop_id,
        nm_id,
        selected_start_date,
        selected_end_date,
        past_start_date,
        past_end_date
    )
);

CREATE INDEX idx_wb_analytics_snapshot_shop_nm
    ON wb_analytics_product_snapshot(shop_id, nm_id);
CREATE INDEX idx_wb_analytics_snapshot_shop_window
    ON wb_analytics_product_snapshot(shop_id, selected_end_date);
CREATE INDEX idx_wb_analytics_snapshot_shop_synced
    ON wb_analytics_product_snapshot(shop_id, synced_at);

CREATE TABLE wb_analytics_product_history (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    card_id BIGINT REFERENCES wb_card(id) ON DELETE SET NULL,
    nm_id BIGINT NOT NULL,
    title TEXT,
    vendor_code TEXT,
    brand_name TEXT,
    subject_id INT,
    subject_name TEXT,
    aggregation_level VARCHAR(16) NOT NULL,
    bucket_date DATE NOT NULL,
    currency VARCHAR(16),
    open_count BIGINT,
    cart_count BIGINT,
    order_count BIGINT,
    order_sum BIGINT,
    buyout_count BIGINT,
    buyout_sum BIGINT,
    buyout_percent INT,
    add_to_cart_conversion INT,
    cart_to_order_conversion INT,
    add_to_wishlist_count BIGINT,
    synced_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_wb_analytics_history_shop_nm_level_date UNIQUE (
        shop_id,
        nm_id,
        aggregation_level,
        bucket_date
    ),
    CONSTRAINT chk_wb_analytics_history_level CHECK (aggregation_level IN ('DAY', 'WEEK'))
);

CREATE INDEX idx_wb_analytics_history_shop_nm
    ON wb_analytics_product_history(shop_id, nm_id);
CREATE INDEX idx_wb_analytics_history_shop_bucket
    ON wb_analytics_product_history(shop_id, bucket_date);
CREATE INDEX idx_wb_analytics_history_shop_synced
    ON wb_analytics_product_history(shop_id, synced_at);
