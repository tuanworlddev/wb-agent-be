TRUNCATE TABLE wb_card_size CASCADE;
TRUNCATE TABLE wb_card CASCADE;
TRUNCATE TABLE wb_sync_log CASCADE;
TRUNCATE TABLE wb_sync_state CASCADE;

CREATE TABLE wb_user (
    user_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email TEXT NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    role TEXT NOT NULL,
    status TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE wb_activation_token (
    token_id UUID PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES wb_user(user_id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE wb_shop (
    shop_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES wb_user(user_id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    status TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE wb_shop_credentials (
    shop_id BIGINT PRIMARY KEY REFERENCES wb_shop(shop_id) ON DELETE CASCADE,
    wb_api_key TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Fix wb_card
ALTER TABLE wb_card_size DROP CONSTRAINT fk_wb_card_size_nm_id;
ALTER TABLE wb_card DROP CONSTRAINT wb_card_pkey;
ALTER TABLE wb_card ADD COLUMN id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY;
ALTER TABLE wb_card ADD COLUMN shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE;
ALTER TABLE wb_card ADD CONSTRAINT uq_wb_card_shop_nm UNIQUE (shop_id, nm_id);

-- Fix wb_card_size
ALTER TABLE wb_card_size ADD COLUMN card_id BIGINT NOT NULL;
ALTER TABLE wb_card_size DROP COLUMN nm_id;
ALTER TABLE wb_card_size ADD CONSTRAINT fk_wb_card_size_card_id FOREIGN KEY (card_id) REFERENCES wb_card(id) ON DELETE CASCADE;

-- Fix wb_sync_state
ALTER TABLE wb_sync_state DROP CONSTRAINT wb_sync_state_pkey;
ALTER TABLE wb_sync_state ADD COLUMN shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE;
ALTER TABLE wb_sync_state ADD PRIMARY KEY (shop_id, sync_name);

-- Fix wb_sync_log
ALTER TABLE wb_sync_log ADD COLUMN shop_id BIGINT NOT NULL REFERENCES wb_shop(shop_id) ON DELETE CASCADE;
