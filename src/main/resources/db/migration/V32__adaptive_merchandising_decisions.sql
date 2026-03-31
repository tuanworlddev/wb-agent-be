ALTER TABLE wb_recommendation
    ADD COLUMN merchandising_details JSONB NOT NULL DEFAULT '{}'::jsonb;
