CREATE TABLE wb_warehouse (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    wb_warehouse_id BIGINT NOT NULL,
    name TEXT NOT NULL,
    office_id INT,
    cargo_type INT,
    delivery_type INT,
    is_deleting BOOLEAN,
    is_processing BOOLEAN,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    synced_at TIMESTAMPTZ,
    CONSTRAINT uq_wb_warehouse_shop_wb UNIQUE (shop_id, wb_warehouse_id)
);

CREATE INDEX idx_wb_warehouse_shop_active ON wb_warehouse(shop_id, is_active);
CREATE INDEX idx_wb_warehouse_shop_wb ON wb_warehouse(shop_id, wb_warehouse_id);

CREATE TABLE wb_stock_level (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    warehouse_id BIGINT NOT NULL REFERENCES wb_warehouse(id) ON DELETE CASCADE,
    card_id BIGINT NOT NULL REFERENCES wb_card(id) ON DELETE CASCADE,
    card_size_id BIGINT NOT NULL REFERENCES wb_card_size(id) ON DELETE CASCADE,
    chrt_id BIGINT NOT NULL,
    amount INT NOT NULL,
    synced_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_wb_stock_level_shop_warehouse_size UNIQUE (shop_id, warehouse_id, card_size_id),
    CONSTRAINT chk_wb_stock_level_amount_non_negative CHECK (amount >= 0)
);

CREATE INDEX idx_wb_stock_level_shop_card ON wb_stock_level(shop_id, card_id);
CREATE INDEX idx_wb_stock_level_shop_chrt ON wb_stock_level(shop_id, chrt_id);
CREATE INDEX idx_wb_stock_level_shop_synced ON wb_stock_level(shop_id, synced_at);

CREATE TABLE wb_stock_snapshot_item (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sync_log_id BIGINT NOT NULL REFERENCES wb_sync_log(id) ON DELETE CASCADE,
    shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    warehouse_id BIGINT NOT NULL REFERENCES wb_warehouse(id) ON DELETE CASCADE,
    card_id BIGINT NOT NULL,
    card_size_id BIGINT NOT NULL,
    nm_id BIGINT NOT NULL,
    chrt_id BIGINT NOT NULL,
    amount INT NOT NULL,
    captured_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_wb_stock_snapshot_item_sync_warehouse_size UNIQUE (sync_log_id, warehouse_id, card_size_id),
    CONSTRAINT chk_wb_stock_snapshot_item_amount_non_negative CHECK (amount >= 0)
);

CREATE INDEX idx_wb_stock_snapshot_item_shop_chrt ON wb_stock_snapshot_item(shop_id, chrt_id);
CREATE INDEX idx_wb_stock_snapshot_item_sync ON wb_stock_snapshot_item(sync_log_id);
CREATE INDEX idx_wb_stock_snapshot_item_shop_captured ON wb_stock_snapshot_item(shop_id, captured_at);
