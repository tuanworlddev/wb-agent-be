CREATE TABLE wb_action_plan (
    id BIGSERIAL PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES wb_shop (shop_id) ON DELETE CASCADE,
    source_type VARCHAR(32) NOT NULL,
    intent VARCHAR(64) NOT NULL,
    action_type VARCHAR(64) NOT NULL,
    target_type VARCHAR(64) NOT NULL,
    target_id BIGINT,
    title VARCHAR(255) NOT NULL,
    reason_summary TEXT NOT NULL,
    proposed_payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    risk_level VARCHAR(16) NOT NULL,
    status VARCHAR(32) NOT NULL,
    failure_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    approved_at TIMESTAMPTZ,
    executed_at TIMESTAMPTZ,
    CONSTRAINT chk_wb_action_plan_source_type
        CHECK (source_type IN ('AI', 'SYSTEM', 'OPERATOR')),
    CONSTRAINT chk_wb_action_plan_intent
        CHECK (intent IN (
            'SYNC_OPERATIONS',
            'AI_ANALYSIS',
            'RECOMMENDATION_MANAGEMENT',
            'LISTING_OPTIMIZATION',
            'ADS_STRATEGY',
            'COMMUNICATION_DRAFTING'
        )),
    CONSTRAINT chk_wb_action_plan_action_type
        CHECK (action_type IN (
            'REFRESH_SYNC',
            'RUN_AI_ANALYSIS',
            'ACK_RECOMMENDATION',
            'PREPARE_LISTING_UPDATE',
            'PREPARE_ADS_STRATEGY',
            'PREPARE_REPLY_DRAFT'
        )),
    CONSTRAINT chk_wb_action_plan_target_type
        CHECK (target_type IN ('SHOP', 'RECOMMENDATION', 'CARD', 'REVIEW_THREAD')),
    CONSTRAINT chk_wb_action_plan_risk_level
        CHECK (risk_level IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_wb_action_plan_status
        CHECK (status IN ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'EXECUTING', 'EXECUTED', 'FAILED', 'REJECTED'))
);

CREATE INDEX idx_wb_action_plan_shop_created
    ON wb_action_plan (shop_id, created_at DESC);

CREATE INDEX idx_wb_action_plan_shop_status_created
    ON wb_action_plan (shop_id, status, created_at DESC);

CREATE INDEX idx_wb_action_plan_shop_action_created
    ON wb_action_plan (shop_id, action_type, created_at DESC);

CREATE INDEX idx_wb_action_plan_shop_intent_created
    ON wb_action_plan (shop_id, intent, created_at DESC);
