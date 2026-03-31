package com.tuandev.wb_agent_be.domain.entity;

public enum ControlPlaneConfigKey {
    ACTIVE_AI_PROVIDER(ControlPlaneConfigGroup.AI_PROVIDER, ControlPlaneValueType.STRING, "GEMINI", true, "Active AI provider reference."),
    ACTIVE_AI_MODEL(ControlPlaneConfigGroup.AI_PROVIDER, ControlPlaneValueType.STRING, "gemini-2.5-flash", true, "Active AI model reference."),
    FALLBACK_AI_PROVIDER(ControlPlaneConfigGroup.AI_PROVIDER, ControlPlaneValueType.STRING, "", false, "Fallback AI provider reference."),
    FALLBACK_AI_MODEL(ControlPlaneConfigGroup.AI_PROVIDER, ControlPlaneValueType.STRING, "", false, "Fallback AI model reference."),
    PROMPT_PACK_VERSION(ControlPlaneConfigGroup.PROMPT, ControlPlaneValueType.STRING, "default-v1", true, "Prompt pack or template version reference."),
    SYNC_CARDS_SCHEDULE_DELAY(ControlPlaneConfigGroup.SYNC, ControlPlaneValueType.DURATION, "PT30M", true, "Cards sync cadence default."),
    SYNC_CARDS_STALE_AFTER(ControlPlaneConfigGroup.SYNC, ControlPlaneValueType.DURATION, "PT30M", true, "Cards staleness window."),
    SYNC_STOCKS_SCHEDULE_DELAY(ControlPlaneConfigGroup.SYNC, ControlPlaneValueType.DURATION, "PT10M", true, "Inventory sync cadence default."),
    SYNC_STOCKS_STALE_AFTER(ControlPlaneConfigGroup.SYNC, ControlPlaneValueType.DURATION, "PT10M", true, "Inventory staleness window."),
    SYNC_ANALYTICS_SCHEDULE_DELAY(ControlPlaneConfigGroup.SYNC, ControlPlaneValueType.DURATION, "PT75M", true, "Analytics sync cadence default."),
    SYNC_ANALYTICS_STALE_AFTER(ControlPlaneConfigGroup.SYNC, ControlPlaneValueType.DURATION, "PT90M", true, "Analytics staleness window."),
    MONITORING_COOLDOWN(ControlPlaneConfigGroup.MONITORING, ControlPlaneValueType.DURATION, "PT30M", true, "Cooldown after a trigger-producing monitoring cycle."),
    MONITORING_DUPLICATE_ACTION_WINDOW(ControlPlaneConfigGroup.MONITORING, ControlPlaneValueType.DURATION, "PT15M", true, "Duplicate-action suppression window."),
    OUTCOME_RUN_AI_ANALYSIS_REEVALUATION_WINDOW(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.DURATION, "PT6H", true, "Delayed reevaluation window for RUN_AI_ANALYSIS outcomes."),
    OUTCOME_ACK_RECOMMENDATION_REEVALUATION_WINDOW(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.DURATION, "PT2H", true, "Delayed reevaluation window for ACK_RECOMMENDATION outcomes."),
    INVENTORY_LOW_STOCK_THRESHOLD(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.INTEGER, "5", true, "Default low-stock threshold used by inventory-focused runtime logic."),
    AUTOPILOT_AUTO_EXECUTE_ACTIONS(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.STRING_LIST, "[\"REFRESH_SYNC\",\"RUN_AI_ANALYSIS\"]", true, "Action types eligible for AUTO_EXECUTE within the backend hard safety ceiling."),
    AUTOPILOT_APPROVAL_REQUIRED_ACTIONS(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.STRING_LIST, "[\"ACK_RECOMMENDATION\",\"CREATE_SELLER_TAG\",\"ASSIGN_SELLER_TAG_TO_CARD\",\"UPDATE_CARD_DESCRIPTION\",\"UPDATE_SELLER_TAG\",\"DELETE_SELLER_TAG\"]", true, "Action types forced to APPROVAL_REQUIRED by admin autopilot policy."),
    AUTOPILOT_MANUAL_ONLY_ACTIONS(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.STRING_LIST, "[\"PREPARE_LISTING_UPDATE\",\"PREPARE_ADS_STRATEGY\",\"PREPARE_REPLY_DRAFT\"]", true, "Action types forced to MANUAL_ONLY by admin autopilot policy."),
    AUTOPILOT_APPROVAL_REQUIRED_RISK_LEVELS(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.STRING_LIST, "[\"MEDIUM\",\"HIGH\"]", true, "Risk levels that always require seller approval."),
    AUTOPILOT_MANUAL_ONLY_RISK_LEVELS(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.STRING_LIST, "[\"CRITICAL\"]", true, "Risk levels that are forced to MANUAL_ONLY."),
    AUTOPILOT_ENABLED_DOMAINS(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.STRING_LIST, "[\"SAFE_SYNC_ANALYSIS\",\"SAFE_INTERNAL_RECOMPUTE\",\"SAFE_WRITE_ACTIONS\",\"MANUAL_PREPARATION\"]", true, "Autopilot action domains enabled for runtime policy resolution."),
    AUTO_EXECUTE_ACTIONS(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.STRING_LIST, "[\"REFRESH_SYNC\",\"RUN_AI_ANALYSIS\"]", true, "Admin-controlled auto-execution subset within the platform-safe ceiling."),
    ALWAYS_REQUIRE_APPROVAL_ACTIONS(ControlPlaneConfigGroup.ACTION_POLICY, ControlPlaneValueType.STRING_LIST, "[\"ACK_RECOMMENDATION\",\"CREATE_SELLER_TAG\",\"ASSIGN_SELLER_TAG_TO_CARD\",\"UPDATE_CARD_DESCRIPTION\",\"UPDATE_SELLER_TAG\",\"DELETE_SELLER_TAG\",\"PREPARE_LISTING_UPDATE\",\"PREPARE_ADS_STRATEGY\",\"PREPARE_REPLY_DRAFT\"]", true, "Actions that must never auto-execute."),
    ALLOWED_RESEARCH_SOURCES(ControlPlaneConfigGroup.RESEARCH_POLICY, ControlPlaneValueType.STRING_LIST, "[\"WB_PUBLIC_PRODUCT_PAGE\",\"WB_OFFICIAL_DOC\",\"INTERNAL_DOCUMENT\",\"APPROVED_COMPETITOR_PAGE\",\"APPROVED_MARKET_REFERENCE\"]", true, "Research source allowlist."),
    FEATURE_ADMIN_CONTROL_PLANE(ControlPlaneConfigGroup.FEATURE_FLAG, ControlPlaneValueType.BOOLEAN, "true", false, "Admin control-plane UI/API feature flag."),
    FEATURE_AUTOPILOT_POLICY(ControlPlaneConfigGroup.FEATURE_FLAG, ControlPlaneValueType.BOOLEAN, "true", true, "Autopilot tier resolution feature flag."),
    FEATURE_COMPETITOR_RESEARCH(ControlPlaneConfigGroup.FEATURE_FLAG, ControlPlaneValueType.BOOLEAN, "true", true, "Competitor research runtime flag."),
    FEATURE_RESEARCH_INGESTION(ControlPlaneConfigGroup.FEATURE_FLAG, ControlPlaneValueType.BOOLEAN, "true", true, "Curated research ingestion runtime flag.");

    private final ControlPlaneConfigGroup group;
    private final ControlPlaneValueType valueType;
    private final String defaultValueLiteral;
    private final boolean runtimeIntegrated;
    private final String description;

    ControlPlaneConfigKey(ControlPlaneConfigGroup group,
                          ControlPlaneValueType valueType,
                          String defaultValueLiteral,
                          boolean runtimeIntegrated,
                          String description) {
        this.group = group;
        this.valueType = valueType;
        this.defaultValueLiteral = defaultValueLiteral;
        this.runtimeIntegrated = runtimeIntegrated;
        this.description = description;
    }

    public ControlPlaneConfigGroup group() {
        return group;
    }

    public ControlPlaneValueType valueType() {
        return valueType;
    }

    public String defaultValueLiteral() {
        return defaultValueLiteral;
    }

    public boolean runtimeIntegrated() {
        return runtimeIntegrated;
    }

    public String description() {
        return description;
    }
}
