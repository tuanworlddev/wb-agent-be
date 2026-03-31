alter table wb_action_outcome
    add column if not exists reevaluation_due_at timestamptz,
    add column if not exists reevaluation_status varchar(32) not null default 'NONE',
    add column if not exists reevaluation_attempted_at timestamptz,
    add column if not exists reevaluation_result varchar(32),
    add column if not exists reevaluation_reason text,
    add column if not exists reevaluation_metrics jsonb,
    add column if not exists reevaluation_delta_metrics jsonb;

create index if not exists idx_wb_action_outcome_reevaluation_status_due
    on wb_action_outcome (reevaluation_status, reevaluation_due_at);
