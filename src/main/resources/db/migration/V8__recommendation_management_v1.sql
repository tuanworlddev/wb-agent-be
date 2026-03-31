ALTER TABLE wb_recommendation
    ADD COLUMN dedupe_key VARCHAR(128),
    ADD COLUMN updated_at TIMESTAMPTZ,
    ADD COLUMN resolved_at TIMESTAMPTZ;

UPDATE wb_recommendation
SET dedupe_key = md5(
        lower(
                regexp_replace(
                        coalesce(intent, '') || '|' || coalesce(title, '') || '|' || coalesce(suggested_action, ''),
                        '[^a-zA-Z0-9]+',
                        ' ',
                        'g'
                )
        )
    ),
    updated_at = coalesce(updated_at, created_at);

ALTER TABLE wb_recommendation
    ALTER COLUMN dedupe_key SET NOT NULL,
    ALTER COLUMN updated_at SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_wb_recommendation_shop_dedupe_status
    ON wb_recommendation (shop_id, dedupe_key, status);

CREATE UNIQUE INDEX IF NOT EXISTS uq_wb_recommendation_unresolved_dedupe
    ON wb_recommendation (shop_id, dedupe_key)
    WHERE status IN ('OPEN', 'ACKNOWLEDGED');
