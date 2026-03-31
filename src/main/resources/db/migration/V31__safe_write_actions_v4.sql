ALTER TABLE wb_action_plan
    DROP CONSTRAINT chk_wb_action_plan_action_type;

ALTER TABLE wb_action_plan
    ADD CONSTRAINT chk_wb_action_plan_action_type
        CHECK (action_type IN (
            'REFRESH_SYNC',
            'RUN_AI_ANALYSIS',
            'ACK_RECOMMENDATION',
            'CREATE_SELLER_TAG',
            'ASSIGN_SELLER_TAG_TO_CARD',
            'UPDATE_CARD_DESCRIPTION',
            'UPDATE_SELLER_TAG',
            'DELETE_SELLER_TAG',
            'PREPARE_LISTING_UPDATE',
            'PREPARE_ADS_STRATEGY',
            'PREPARE_REPLY_DRAFT'
        ));
