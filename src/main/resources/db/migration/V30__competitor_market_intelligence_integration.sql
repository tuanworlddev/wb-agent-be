alter table wb_recommendation
    add column if not exists competitor_influence_summary text,
    add column if not exists competitor_signal_strength integer not null default 0,
    add column if not exists market_trend_summary text,
    add column if not exists market_trend_signal_strength integer not null default 0;
