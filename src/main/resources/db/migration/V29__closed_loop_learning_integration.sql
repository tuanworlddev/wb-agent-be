alter table wb_recommendation
    add column if not exists learning_influence_summary text;

alter table wb_recommendation
    add column if not exists learning_signal_count integer not null default 0;

alter table wb_recommendation
    add column if not exists learning_confidence_adjustment integer not null default 0;
