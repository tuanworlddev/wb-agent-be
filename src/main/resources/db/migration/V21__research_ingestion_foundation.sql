create table if not exists wb_research_source (
    id bigserial primary key,
    source_type varchar(64) not null,
    source_reference varchar(1024) not null,
    title varchar(500),
    enabled boolean not null default true,
    ingestion_status varchar(32) not null,
    last_content_checksum varchar(128),
    content_version bigint not null default 0,
    fetched_at timestamptz,
    indexed_at timestamptz,
    last_error text,
    normalized_metadata jsonb,
    created_by_user_id bigint not null,
    updated_by_user_id bigint,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create unique index if not exists uq_wb_research_source_type_reference
    on wb_research_source(source_type, source_reference);

create index if not exists idx_wb_research_source_status_updated
    on wb_research_source(ingestion_status, updated_at desc);

create index if not exists idx_wb_research_source_type_enabled
    on wb_research_source(source_type, enabled, updated_at desc);

create table if not exists wb_research_document (
    id bigserial primary key,
    source_id bigint not null references wb_research_source(id) on delete cascade,
    content_checksum varchar(128) not null,
    content_version bigint not null,
    parsed_text text not null,
    normalized_metadata jsonb,
    indexed_at timestamptz not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create unique index if not exists uq_wb_research_document_source
    on wb_research_document(source_id);

create index if not exists idx_wb_research_document_indexed
    on wb_research_document(indexed_at desc);

create table if not exists wb_research_chunk (
    id bigserial primary key,
    source_id bigint not null references wb_research_source(id) on delete cascade,
    document_id bigint not null references wb_research_document(id) on delete cascade,
    chunk_index integer not null,
    content_checksum varchar(128) not null,
    chunk_text text not null,
    normalized_metadata jsonb,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);

create unique index if not exists uq_wb_research_chunk_document_index
    on wb_research_chunk(document_id, chunk_index);

create index if not exists idx_wb_research_chunk_source_index
    on wb_research_chunk(source_id, chunk_index);
