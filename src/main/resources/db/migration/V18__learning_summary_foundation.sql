create table wb_learning_summary (
    id bigserial primary key,
    shop_id bigint not null references wb_shop(shop_id) on delete cascade,
    learning_scope_type varchar(32) not null,
    learning_scope_key varchar(128) not null,
    success_count integer not null default 0,
    no_effect_count integer not null default 0,
    negative_count integer not null default 0,
    inconclusive_count integer not null default 0,
    success_rate double precision not null default 0,
    negative_rate double precision not null default 0,
    avg_delta_summary jsonb not null default '{}'::jsonb,
    last_evaluated_at timestamptz,
    updated_at timestamptz not null
);

create unique index uq_wb_learning_summary_scope
    on wb_learning_summary(shop_id, learning_scope_type, learning_scope_key);

create index idx_wb_learning_summary_shop_scope_updated
    on wb_learning_summary(shop_id, learning_scope_type, updated_at);

create index idx_wb_learning_summary_shop_success_updated
    on wb_learning_summary(shop_id, success_rate, updated_at);
