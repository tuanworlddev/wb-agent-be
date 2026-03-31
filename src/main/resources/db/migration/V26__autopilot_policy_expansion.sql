ALTER TABLE wb_action_plan
    ADD COLUMN policy_details jsonb NOT NULL DEFAULT '{}'::jsonb;
