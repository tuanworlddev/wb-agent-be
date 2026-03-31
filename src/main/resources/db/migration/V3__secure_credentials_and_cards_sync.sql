TRUNCATE TABLE wb_card_size CASCADE;
TRUNCATE TABLE wb_card CASCADE;
TRUNCATE TABLE wb_sync_log CASCADE;
TRUNCATE TABLE wb_sync_state CASCADE;
TRUNCATE TABLE wb_shop_credentials CASCADE;

ALTER TABLE wb_shop_credentials
    DROP COLUMN wb_api_key,
    ADD COLUMN wb_api_key_encrypted TEXT NOT NULL,
    ADD COLUMN wb_api_key_masked VARCHAR(64) NOT NULL;

ALTER TABLE wb_user
    ADD CONSTRAINT chk_wb_user_role
        CHECK (role IN ('ROLE_ADMIN', 'ROLE_SELLER')),
    ADD CONSTRAINT chk_wb_user_status
        CHECK (status IN ('PENDING', 'ACTIVE', 'DISABLED'));

ALTER TABLE wb_shop
    ADD CONSTRAINT chk_wb_shop_status
        CHECK (status IN ('ACTIVE', 'DISCONNECTED', 'DISABLED'));

ALTER TABLE wb_card
    ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE wb_card
    ALTER COLUMN nm_id SET NOT NULL;

ALTER TABLE wb_card_size
    DROP CONSTRAINT wb_card_size_pkey;

ALTER TABLE wb_card_size
    ADD COLUMN id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY;

ALTER TABLE wb_card_size
    ALTER COLUMN chrt_id SET NOT NULL;

ALTER TABLE wb_card_size
    ADD CONSTRAINT uq_wb_card_size_card_chrt UNIQUE (card_id, chrt_id);
