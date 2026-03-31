create table wb_strategy (
    id bigserial primary key,
    shop_id bigint not null references wb_shop(shop_id) on delete cascade,
    strategy_type varchar(32) not null,
    title varchar(255) not null,
    summary text not null,
    priority_score integer not null,
    risk_level varchar(16) not null,
    time_horizon varchar(16) not null,
    focus_products jsonb not null default '[]'::jsonb,
    supporting_signals jsonb not null default '{}'::jsonb,
    status varchar(16) not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint chk_wb_strategy_priority_score check (priority_score between 0 and 100),
    constraint chk_wb_strategy_type check (strategy_type in ('GROWTH', 'DEFENSIVE', 'RECOVERY', 'OPTIMIZATION', 'TESTING')),
    constraint chk_wb_strategy_risk_level check (risk_level in ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    constraint chk_wb_strategy_time_horizon check (time_horizon in ('SHORT', 'MID', 'LONG')),
    constraint chk_wb_strategy_status check (status in ('ACTIVE', 'COMPLETED', 'ARCHIVED'))
);

create index idx_wb_strategy_shop_priority on wb_strategy(shop_id, priority_score desc, created_at desc);
create index idx_wb_strategy_shop_status_priority on wb_strategy(shop_id, status, priority_score desc, created_at desc);
create index idx_wb_strategy_shop_type_status on wb_strategy(shop_id, strategy_type, status, created_at desc);

create table wb_strategy_action_plan (
    id bigserial primary key,
    strategy_id bigint not null references wb_strategy(id) on delete cascade,
    action_plan_id bigint not null references wb_action_plan(id) on delete cascade,
    position integer not null,
    created_at timestamptz not null,
    constraint uq_wb_strategy_action_plan unique (strategy_id, action_plan_id)
);

create index idx_wb_strategy_action_plan_strategy on wb_strategy_action_plan(strategy_id, position);
create index idx_wb_strategy_action_plan_action on wb_strategy_action_plan(action_plan_id);
