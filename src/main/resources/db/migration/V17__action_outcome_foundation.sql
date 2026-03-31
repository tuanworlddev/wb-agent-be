create table wb_action_outcome (
    id bigserial primary key,
    action_plan_id bigint not null references wb_action_plan(id) on delete cascade,
    shop_id bigint not null references wb_shop(shop_id) on delete cascade,
    nm_id bigint null,
    action_type varchar(64) not null,
    before_metrics jsonb not null,
    after_metrics jsonb null,
    delta_metrics jsonb not null,
    evaluation_result varchar(32) not null,
    evaluation_reason text not null,
    measured_from timestamptz not null,
    measured_to timestamptz null,
    evaluated_at timestamptz not null,
    created_at timestamptz not null
);

create unique index uq_wb_action_outcome_action_plan
    on wb_action_outcome(action_plan_id);

create index idx_wb_action_outcome_shop_created
    on wb_action_outcome(shop_id, created_at desc);

create index idx_wb_action_outcome_shop_action_created
    on wb_action_outcome(shop_id, action_type, created_at desc);

create index idx_wb_action_outcome_shop_result_created
    on wb_action_outcome(shop_id, evaluation_result, created_at desc);
