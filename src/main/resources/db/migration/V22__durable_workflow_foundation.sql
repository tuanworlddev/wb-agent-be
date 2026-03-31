create table if not exists wb_workflow_instance (
    id bigserial primary key,
    workflow_type varchar(64) not null,
    business_key_type varchar(64) not null,
    business_key_value varchar(255) not null,
    workflow_id varchar(255) not null,
    run_id varchar(255),
    status varchar(32) not null,
    current_step varchar(128),
    last_error text,
    started_at timestamptz not null,
    updated_at timestamptz not null,
    completed_at timestamptz
);

create unique index if not exists uq_wb_workflow_instance_business
    on wb_workflow_instance (workflow_type, business_key_type, business_key_value);

create unique index if not exists uq_wb_workflow_instance_workflow_id
    on wb_workflow_instance (workflow_id);

create index if not exists idx_wb_workflow_instance_status_updated
    on wb_workflow_instance (status, updated_at desc);
