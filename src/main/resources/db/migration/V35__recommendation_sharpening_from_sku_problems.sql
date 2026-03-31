alter table wb_recommendation
    add column if not exists source_type varchar(32) not null default 'AI_ANALYSIS',
    add column if not exists sku_problem_id bigint,
    add column if not exists problem_type varchar(64),
    add column if not exists nm_id bigint,
    add column if not exists card_id bigint;

create index if not exists idx_wb_recommendation_shop_source_created
    on wb_recommendation (shop_id, source_type, created_at desc);

create index if not exists idx_wb_recommendation_shop_problem_status
    on wb_recommendation (shop_id, problem_type, status, created_at desc);

create index if not exists idx_wb_recommendation_shop_nm_status
    on wb_recommendation (shop_id, nm_id, status, created_at desc);

alter table if exists wb_recommendation
    add constraint fk_wb_recommendation_sku_problem
        foreign key (sku_problem_id) references wb_sku_problem(id);
