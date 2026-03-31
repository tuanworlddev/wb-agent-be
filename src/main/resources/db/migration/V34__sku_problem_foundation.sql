create table if not exists wb_sku_problem (
    id bigserial primary key,
    shop_id bigint not null references wb_shop(shop_id),
    card_id bigint not null references wb_card(id),
    nm_id bigint not null,
    problem_type varchar(64) not null,
    severity varchar(16) not null,
    score integer not null,
    title varchar(255) not null,
    summary text not null,
    reason text not null,
    suggested_action varchar(64) not null,
    source_window_start_date date null,
    source_window_end_date date null,
    signals jsonb null,
    status varchar(16) not null,
    first_detected_at timestamptz not null,
    last_detected_at timestamptz not null,
    resolved_at timestamptz null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint uq_wb_sku_problem_shop_nm_type unique (shop_id, nm_id, problem_type)
);

create index if not exists idx_wb_sku_problem_shop_status_score
    on wb_sku_problem (shop_id, status, score desc);

create index if not exists idx_wb_sku_problem_shop_severity_score
    on wb_sku_problem (shop_id, severity, score desc);

create index if not exists idx_wb_sku_problem_shop_type_score
    on wb_sku_problem (shop_id, problem_type, score desc);

create index if not exists idx_wb_sku_problem_shop_updated
    on wb_sku_problem (shop_id, updated_at desc);

alter table wb_recommendation
    alter column analysis_request_id drop not null;

alter table wb_recommendation
    alter column ai_recommendation_id drop not null;
