ALTER TABLE wb_sync_state
    ADD COLUMN last_attempt_at TIMESTAMPTZ,
    ADD COLUMN next_scheduled_at TIMESTAMPTZ,
    ADD COLUMN stale_after_at TIMESTAMPTZ,
    ADD COLUMN failure_count INT NOT NULL DEFAULT 0;

CREATE INDEX idx_wb_sync_state_shop_sync
    ON wb_sync_state(shop_id, sync_name);

CREATE INDEX idx_wb_sync_state_sync_next_scheduled
    ON wb_sync_state(sync_name, next_scheduled_at);
