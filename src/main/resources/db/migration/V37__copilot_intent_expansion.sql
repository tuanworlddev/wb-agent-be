ALTER TABLE wb_ai_analysis_request
    DROP CONSTRAINT IF EXISTS chk_wb_ai_analysis_request_intent;

ALTER TABLE wb_ai_analysis_request
    ADD CONSTRAINT chk_wb_ai_analysis_request_intent CHECK (
        intent IN (
            'INVENTORY_HEALTH',
            'SLOW_MOVERS',
            'AD_CANDIDATES',
            'SEASONAL_OPPORTUNITIES',
            'SHOP_HEALTH_SUMMARY',
            'TOP_PRIORITIES_TODAY',
            'EXPLAIN_PROBLEM',
            'EXPLAIN_RECOMMENDATION',
            'EXPLAIN_ACTION',
            'WHAT_SHOULD_I_FIX_FIRST'
        )
    );
