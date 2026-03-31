alter table wb_action_plan
    add column if not exists context_details jsonb not null default '{}'::jsonb;

alter table wb_action_plan
    drop constraint if exists chk_wb_action_plan_status;

alter table wb_action_plan
    add constraint chk_wb_action_plan_status
        check (status in ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'COMPLETED', 'EXECUTING', 'EXECUTED', 'FAILED', 'REJECTED'));

create index if not exists idx_wb_action_plan_shop_source_created
    on wb_action_plan (shop_id, source_type, created_at desc);
