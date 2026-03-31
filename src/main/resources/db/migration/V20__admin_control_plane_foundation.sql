create table if not exists wb_control_plane_config (
    id bigserial primary key,
    config_group varchar(64) not null,
    config_key varchar(128) not null,
    value_type varchar(32) not null,
    scope varchar(32) not null,
    enabled boolean not null default true,
    string_value varchar(512),
    number_value bigint,
    boolean_value boolean,
    json_value text,
    updated_by_user_id bigint,
    updated_at timestamptz not null default now()
);

create unique index if not exists uq_wb_control_plane_config_key
    on wb_control_plane_config(scope, config_key);

create index if not exists idx_wb_control_plane_config_group_updated
    on wb_control_plane_config(config_group, updated_at desc);

create table if not exists wb_control_plane_audit_log (
    id bigserial primary key,
    config_group varchar(64) not null,
    config_key varchar(128) not null,
    scope varchar(32) not null,
    before_enabled boolean,
    after_enabled boolean,
    before_value_json text,
    after_value_json text,
    updated_by_user_id bigint not null,
    updated_at timestamptz not null default now()
);

create index if not exists idx_wb_control_plane_audit_key_updated
    on wb_control_plane_audit_log(config_key, updated_at desc);
