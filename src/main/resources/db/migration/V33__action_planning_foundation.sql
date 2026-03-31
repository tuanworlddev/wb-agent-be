ALTER TABLE wb_action_plan
    ADD COLUMN IF NOT EXISTS planning_details JSONB NOT NULL DEFAULT '{}'::jsonb;
