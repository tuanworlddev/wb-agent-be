package com.tuandev.wb_agent_be.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneItemResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneListResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneUpdateRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicyDomain;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigGroup;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneScope;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneValueType;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.entity.WbControlPlaneAuditLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbControlPlaneConfigEntity;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneAuditLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ControlPlaneService {

    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
    };

    private static final Set<ControlPlaneConfigGroup> POLICY_GROUPS = EnumSet.of(
            ControlPlaneConfigGroup.ACTION_POLICY,
            ControlPlaneConfigGroup.RESEARCH_POLICY
    );

    private static final Set<ControlPlaneConfigKey> LEGACY_POLICY_KEYS = EnumSet.of(
            ControlPlaneConfigKey.AUTO_EXECUTE_ACTIONS,
            ControlPlaneConfigKey.ALWAYS_REQUIRE_APPROVAL_ACTIONS
    );

    private static final Set<ActionType> PLATFORM_AUTO_EXECUTION_CEILING = EnumSet.of(
            ActionType.REFRESH_SYNC,
            ActionType.RUN_AI_ANALYSIS,
            ActionType.CREATE_SELLER_TAG,
            ActionType.DELETE_SELLER_TAG,
            ActionType.ACK_RECOMMENDATION
    );

    private final WbControlPlaneConfigRepository configRepository;
    private final WbControlPlaneAuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public AdminControlPlaneListResponse listConfigs(ControlPlaneConfigGroup group) {
        List<AdminControlPlaneItemResponse> items = Arrays.stream(ControlPlaneConfigKey.values())
                .filter(key -> group == null || key.group() == group)
                .filter(key -> !POLICY_GROUPS.contains(key.group()) && key.group() != ControlPlaneConfigGroup.FEATURE_FLAG)
                .map(this::toResponse)
                .sorted(Comparator.comparing(AdminControlPlaneItemResponse::configGroup)
                        .thenComparing(item -> item.configKey().name()))
                .toList();
        return new AdminControlPlaneListResponse(items, OffsetDateTime.now().toString());
    }

    @Transactional(readOnly = true)
    public AdminControlPlaneListResponse listPolicyConfigs() {
        List<AdminControlPlaneItemResponse> items = Arrays.stream(ControlPlaneConfigKey.values())
                .filter(key -> POLICY_GROUPS.contains(key.group()))
                .filter(key -> !LEGACY_POLICY_KEYS.contains(key))
                .map(this::toResponse)
                .sorted(Comparator.comparing(AdminControlPlaneItemResponse::configGroup)
                        .thenComparing(item -> item.configKey().name()))
                .toList();
        return new AdminControlPlaneListResponse(items, OffsetDateTime.now().toString());
    }

    @Transactional(readOnly = true)
    public AdminControlPlaneListResponse listFeatureFlags() {
        List<AdminControlPlaneItemResponse> items = Arrays.stream(ControlPlaneConfigKey.values())
                .filter(key -> key.group() == ControlPlaneConfigGroup.FEATURE_FLAG)
                .map(this::toResponse)
                .sorted(Comparator.comparing(item -> item.configKey().name()))
                .toList();
        return new AdminControlPlaneListResponse(items, OffsetDateTime.now().toString());
    }

    @Transactional
    public AdminControlPlaneItemResponse updateConfig(Long adminUserId,
                                                      ControlPlaneConfigKey key,
                                                      AdminControlPlaneUpdateRequest request) {
        if (POLICY_GROUPS.contains(key.group()) || key.group() == ControlPlaneConfigGroup.FEATURE_FLAG) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use the matching policy or feature-flag endpoint for this key");
        }
        return upsert(adminUserId, key, request);
    }

    @Transactional
    public AdminControlPlaneItemResponse updatePolicy(Long adminUserId,
                                                      ControlPlaneConfigKey key,
                                                      AdminControlPlaneUpdateRequest request) {
        if (!POLICY_GROUPS.contains(key.group())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This key is not a policy config");
        }
        return upsert(adminUserId, key, request);
    }

    @Transactional
    public AdminControlPlaneItemResponse updateFeatureFlag(Long adminUserId,
                                                           ControlPlaneConfigKey key,
                                                           AdminControlPlaneUpdateRequest request) {
        if (key.group() != ControlPlaneConfigGroup.FEATURE_FLAG) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This key is not a feature flag");
        }
        return upsert(adminUserId, key, request);
    }

    @Transactional
    public AdminControlPlaneItemResponse upsert(Long adminUserId,
                                                ControlPlaneConfigKey key,
                                                AdminControlPlaneUpdateRequest request) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Update payload is required");
        }

        WbControlPlaneConfigEntity entity = configRepository.findByScopeAndConfigKey(ControlPlaneScope.GLOBAL, key)
                .orElseGet(() -> {
                    WbControlPlaneConfigEntity created = new WbControlPlaneConfigEntity();
                    created.setConfigGroup(key.group());
                    created.setConfigKey(key);
                    created.setValueType(key.valueType());
                    created.setScope(ControlPlaneScope.GLOBAL);
                    created.setEnabled(true);
                    return created;
                });

        Object beforeValue = effectiveValue(entity.getConfigKey(), entity, true);
        Boolean beforeEnabled = entity.getEnabled();

        Object normalizedValue = normalizeRequestedValue(key, objectMapper.valueToTree(request.value()));
        writeTypedValue(entity, normalizedValue);
        entity.setEnabled(request.enabled() == null ? Boolean.TRUE.equals(entity.getEnabled()) : request.enabled());
        entity.setUpdatedByUserId(adminUserId);
        entity.setUpdatedAt(OffsetDateTime.now());
        WbControlPlaneConfigEntity saved = configRepository.save(entity);

        auditLogRepository.save(toAuditLog(adminUserId, saved, beforeEnabled, beforeValue, effectiveValue(saved.getConfigKey(), saved, true)));
        return toResponse(saved.getConfigKey());
    }

    @Transactional(readOnly = true)
    public Duration monitoringCooldown(Duration fallback) {
        return durationValue(ControlPlaneConfigKey.MONITORING_COOLDOWN, fallback);
    }

    @Transactional(readOnly = true)
    public Duration duplicateActionWindow(Duration fallback) {
        return durationValue(ControlPlaneConfigKey.MONITORING_DUPLICATE_ACTION_WINDOW, fallback);
    }

    @Transactional(readOnly = true)
    public Duration outcomeReevaluationWindow(ActionType actionType, Duration fallback) {
        return switch (actionType) {
            case RUN_AI_ANALYSIS -> durationValue(ControlPlaneConfigKey.OUTCOME_RUN_AI_ANALYSIS_REEVALUATION_WINDOW, fallback);
            case ACK_RECOMMENDATION -> durationValue(ControlPlaneConfigKey.OUTCOME_ACK_RECOMMENDATION_REEVALUATION_WINDOW, fallback);
            default -> fallback;
        };
    }

    @Transactional(readOnly = true)
    public Duration syncScheduleDelay(SyncType syncType, Duration fallback) {
        return durationValue(scheduleKey(syncType), fallback);
    }

    @Transactional(readOnly = true)
    public Duration syncStaleAfter(SyncType syncType, Duration fallback) {
        return durationValue(staleKey(syncType), fallback);
    }

    @Transactional(readOnly = true)
    public int inventoryLowStockThreshold(int fallback) {
        return integerValue(ControlPlaneConfigKey.INVENTORY_LOW_STOCK_THRESHOLD, fallback);
    }

    @Transactional(readOnly = true)
    public Set<ActionType> autoExecuteActions() {
        Set<ActionType> configured = enumSetValue(ControlPlaneConfigKey.AUTOPILOT_AUTO_EXECUTE_ACTIONS, ActionType.class);
        configured.retainAll(PLATFORM_AUTO_EXECUTION_CEILING);
        return configured;
    }

    @Transactional(readOnly = true)
    public boolean requiresApproval(ActionType actionType) {
        return enumSetValue(ControlPlaneConfigKey.AUTOPILOT_APPROVAL_REQUIRED_ACTIONS, ActionType.class).contains(actionType);
    }

    @Transactional(readOnly = true)
    public boolean isAutoExecutionAllowed(ActionType actionType) {
        return PLATFORM_AUTO_EXECUTION_CEILING.contains(actionType)
                && autoExecuteActions().contains(actionType)
                && !requiresApproval(actionType)
                && !manualOnlyActions().contains(actionType);
    }

    @Transactional(readOnly = true)
    public Set<ActionType> manualOnlyActions() {
        return enumSetValue(ControlPlaneConfigKey.AUTOPILOT_MANUAL_ONLY_ACTIONS, ActionType.class);
    }

    @Transactional(readOnly = true)
    public Set<ActionPlanRiskLevel> approvalRequiredRiskLevels() {
        return enumSetValue(ControlPlaneConfigKey.AUTOPILOT_APPROVAL_REQUIRED_RISK_LEVELS, ActionPlanRiskLevel.class);
    }

    @Transactional(readOnly = true)
    public Set<ActionPlanRiskLevel> manualOnlyRiskLevels() {
        return enumSetValue(ControlPlaneConfigKey.AUTOPILOT_MANUAL_ONLY_RISK_LEVELS, ActionPlanRiskLevel.class);
    }

    @Transactional(readOnly = true)
    public Set<AutopilotPolicyDomain> enabledAutopilotDomains() {
        return enumSetValue(ControlPlaneConfigKey.AUTOPILOT_ENABLED_DOMAINS, AutopilotPolicyDomain.class);
    }

    @Transactional(readOnly = true)
    public boolean isResearchSourceAllowed(ResearchSourceType sourceType) {
        return enumSetValue(ControlPlaneConfigKey.ALLOWED_RESEARCH_SOURCES, ResearchSourceType.class).contains(sourceType);
    }

    @Transactional(readOnly = true)
    public boolean isFeatureEnabled(ControlPlaneConfigKey key) {
        if (key.group() != ControlPlaneConfigGroup.FEATURE_FLAG) {
            throw new IllegalArgumentException("Config key is not a feature flag: " + key);
        }
        return booleanValue(key, Boolean.parseBoolean(key.defaultValueLiteral()));
    }

    @Transactional(readOnly = true)
    public String activeAiProvider() {
        return stringValue(ControlPlaneConfigKey.ACTIVE_AI_PROVIDER, ControlPlaneConfigKey.ACTIVE_AI_PROVIDER.defaultValueLiteral());
    }

    @Transactional(readOnly = true)
    public String activeAiModel(String fallback) {
        return stringValue(ControlPlaneConfigKey.ACTIVE_AI_MODEL, fallback);
    }

    @Transactional(readOnly = true)
    public String promptPackVersion() {
        return stringValue(ControlPlaneConfigKey.PROMPT_PACK_VERSION, ControlPlaneConfigKey.PROMPT_PACK_VERSION.defaultValueLiteral());
    }

    private AdminControlPlaneItemResponse toResponse(ControlPlaneConfigKey key) {
        Optional<WbControlPlaneConfigEntity> persisted = configRepository.findByScopeAndConfigKey(ControlPlaneScope.GLOBAL, key);
        WbControlPlaneConfigEntity entity = persisted.orElse(null);
        boolean usingDefault = entity == null || !Boolean.TRUE.equals(entity.getEnabled());
        Object value = effectiveValue(key, entity, true);
        return new AdminControlPlaneItemResponse(
                entity == null ? null : entity.getId(),
                key.group(),
                key,
                key.valueType(),
                ControlPlaneScope.GLOBAL,
                entity == null ? true : Boolean.TRUE.equals(entity.getEnabled()),
                value,
                key.description(),
                key.runtimeIntegrated(),
                usingDefault,
                entity == null ? null : entity.getUpdatedByUserId(),
                entity == null || entity.getUpdatedAt() == null ? null : entity.getUpdatedAt().toString()
        );
    }

    private Object effectiveValue(ControlPlaneConfigKey key, WbControlPlaneConfigEntity entity, boolean fallBackToDefault) {
        if (entity == null || !Boolean.TRUE.equals(entity.getEnabled())) {
            return fallBackToDefault ? defaultValue(key) : null;
        }

        return switch (key.valueType()) {
            case STRING, DURATION -> entity.getStringValue() == null && fallBackToDefault ? defaultValue(key) : entity.getStringValue();
            case INTEGER -> entity.getNumberValue() == null && fallBackToDefault ? defaultValue(key) : entity.getNumberValue();
            case BOOLEAN -> entity.getBooleanValue() == null && fallBackToDefault ? defaultValue(key) : entity.getBooleanValue();
            case STRING_LIST -> parseStringList(entity.getJsonValue(), key.defaultValueLiteral());
        };
    }

    private Object defaultValue(ControlPlaneConfigKey key) {
        return switch (key.valueType()) {
            case STRING -> key.defaultValueLiteral();
            case DURATION -> DurationStyle.detectAndParse(key.defaultValueLiteral()).toString();
            case INTEGER -> Integer.parseInt(key.defaultValueLiteral());
            case BOOLEAN -> Boolean.parseBoolean(key.defaultValueLiteral());
            case STRING_LIST -> parseStringList(null, key.defaultValueLiteral());
        };
    }

    private Object normalizeRequestedValue(ControlPlaneConfigKey key, JsonNode rawValue) {
        if (rawValue == null || rawValue.isNull()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A typed value is required for " + key.name());
        }
        Object normalized = switch (key.valueType()) {
            case STRING -> requireNonBlank(rawValue.asText(null), key.name());
            case INTEGER -> {
                if (!rawValue.canConvertToLong()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key.name() + " requires an integer value");
                }
                long value = rawValue.longValue();
                if (value <= 0) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key.name() + " must be greater than zero");
                }
                yield value;
            }
            case BOOLEAN -> {
                if (!rawValue.isBoolean()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key.name() + " requires a boolean value");
                }
                yield rawValue.booleanValue();
            }
            case DURATION -> parseDurationLiteral(requireNonBlank(rawValue.asText(null), key.name())).toString();
            case STRING_LIST -> normalizeStringList(rawValue, key);
        };
        validateKeySpecificRules(key, normalized);
        return normalized;
    }

    private void validateKeySpecificRules(ControlPlaneConfigKey key, Object normalized) {
        switch (key) {
            case ACTIVE_AI_PROVIDER, FALLBACK_AI_PROVIDER -> {
                String provider = String.valueOf(normalized).trim().toUpperCase(Locale.ROOT);
                if (!provider.isBlank() && !"GEMINI".equals(provider) && !"NONE".equals(provider)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only GEMINI or NONE are supported provider references in this runtime");
                }
            }
            case AUTOPILOT_AUTO_EXECUTE_ACTIONS, AUTOPILOT_APPROVAL_REQUIRED_ACTIONS, AUTOPILOT_MANUAL_ONLY_ACTIONS,
                    AUTO_EXECUTE_ACTIONS, ALWAYS_REQUIRE_APPROVAL_ACTIONS -> validateActionTypeList(key, castStringList(normalized));
            case AUTOPILOT_APPROVAL_REQUIRED_RISK_LEVELS, AUTOPILOT_MANUAL_ONLY_RISK_LEVELS ->
                    validateRiskLevelList(key, castStringList(normalized));
            case AUTOPILOT_ENABLED_DOMAINS -> validateAutopilotDomainList(castStringList(normalized));
            case ALLOWED_RESEARCH_SOURCES -> validateResearchSourceList(castStringList(normalized));
            default -> {
            }
        }
    }

    private void validateActionTypeList(ControlPlaneConfigKey key, List<String> values) {
        if (values.isEmpty()) {
            return;
        }
        for (String value : values) {
            try {
                ActionType.valueOf(value);
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key.name() + " contains an unsupported action type: " + value);
            }
        }
    }

    private void validateResearchSourceList(List<String> values) {
        for (String value : values) {
            try {
                ResearchSourceType.valueOf(value);
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ALLOWED_RESEARCH_SOURCES contains an unsupported source: " + value);
            }
        }
    }

    private void validateRiskLevelList(ControlPlaneConfigKey key, List<String> values) {
        for (String value : values) {
            try {
                ActionPlanRiskLevel.valueOf(value);
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key.name() + " contains an unsupported risk level: " + value);
            }
        }
    }

    private void validateAutopilotDomainList(List<String> values) {
        for (String value : values) {
            try {
                AutopilotPolicyDomain.valueOf(value);
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "AUTOPILOT_ENABLED_DOMAINS contains an unsupported domain: " + value);
            }
        }
    }

    private void writeTypedValue(WbControlPlaneConfigEntity entity, Object normalizedValue) {
        entity.setStringValue(null);
        entity.setNumberValue(null);
        entity.setBooleanValue(null);
        entity.setJsonValue(null);

        switch (entity.getValueType()) {
            case STRING, DURATION -> entity.setStringValue(String.valueOf(normalizedValue));
            case INTEGER -> entity.setNumberValue(((Number) normalizedValue).longValue());
            case BOOLEAN -> entity.setBooleanValue((Boolean) normalizedValue);
            case STRING_LIST -> entity.setJsonValue(writeJson(castStringList(normalizedValue)));
        }
    }

    private WbControlPlaneAuditLogEntity toAuditLog(Long adminUserId,
                                                    WbControlPlaneConfigEntity saved,
                                                    Boolean beforeEnabled,
                                                    Object beforeValue,
                                                    Object afterValue) {
        WbControlPlaneAuditLogEntity audit = new WbControlPlaneAuditLogEntity();
        audit.setConfigGroup(saved.getConfigGroup());
        audit.setConfigKey(saved.getConfigKey());
        audit.setScope(saved.getScope());
        audit.setBeforeEnabled(beforeEnabled);
        audit.setAfterEnabled(saved.getEnabled());
        audit.setBeforeValueJson(writeJson(beforeValue));
        audit.setAfterValueJson(writeJson(afterValue));
        audit.setUpdatedByUserId(adminUserId);
        audit.setUpdatedAt(saved.getUpdatedAt());
        return audit;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize control-plane audit value", ex);
        }
    }

    private String requireNonBlank(String value, String key) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key + " requires a non-blank value");
        }
        return value.trim();
    }

    private Duration parseDurationLiteral(String literal) {
        try {
            return DurationStyle.detectAndParse(literal);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duration value is invalid: " + literal);
        }
    }

    private List<String> normalizeStringList(JsonNode rawValue, ControlPlaneConfigKey key) {
        List<String> values = new ArrayList<>();
        if (rawValue.isArray()) {
            rawValue.forEach(item -> values.add(requireNonBlank(item.asText(null), key.name()).toUpperCase(Locale.ROOT)));
        } else if (rawValue.isTextual()) {
            String raw = rawValue.asText("");
            Arrays.stream(raw.split(","))
                    .map(String::trim)
                    .filter(value -> !value.isBlank())
                    .map(value -> value.toUpperCase(Locale.ROOT))
                    .forEach(values::add);
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, key.name() + " requires an array or comma-separated string");
        }
        return new ArrayList<>(new LinkedHashSet<>(values));
    }

    private List<String> castStringList(Object normalized) {
        if (normalized instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }

    private List<String> parseStringList(String storedJson, String defaultLiteral) {
        String source = storedJson == null || storedJson.isBlank() ? defaultLiteral : storedJson;
        try {
            return objectMapper.readValue(source, STRING_LIST_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to parse control-plane string-list value", ex);
        }
    }

    private Duration durationValue(ControlPlaneConfigKey key, Duration fallback) {
        Object value = effectiveValue(key, configRepository.findByScopeAndConfigKey(ControlPlaneScope.GLOBAL, key).orElse(null), true);
        if (value instanceof String literal && !literal.isBlank()) {
            return parseDurationLiteral(literal);
        }
        return fallback;
    }

    private int integerValue(ControlPlaneConfigKey key, int fallback) {
        Object value = effectiveValue(key, configRepository.findByScopeAndConfigKey(ControlPlaneScope.GLOBAL, key).orElse(null), true);
        if (value instanceof Number number) {
            return number.intValue();
        }
        return fallback;
    }

    private boolean booleanValue(ControlPlaneConfigKey key, boolean fallback) {
        Object value = effectiveValue(key, configRepository.findByScopeAndConfigKey(ControlPlaneScope.GLOBAL, key).orElse(null), true);
        if (value instanceof Boolean flag) {
            return flag;
        }
        return fallback;
    }

    private String stringValue(ControlPlaneConfigKey key, String fallback) {
        Object value = effectiveValue(key, configRepository.findByScopeAndConfigKey(ControlPlaneScope.GLOBAL, key).orElse(null), true);
        if (value instanceof String string && !string.isBlank()) {
            return string;
        }
        return fallback;
    }

    private <E extends Enum<E>> Set<E> enumSetValue(ControlPlaneConfigKey key, Class<E> enumType) {
        Object value = effectiveValue(key, configRepository.findByScopeAndConfigKey(ControlPlaneScope.GLOBAL, key).orElse(null), true);
        if (!(value instanceof List<?> list)) {
            return EnumSet.noneOf(enumType);
        }

        Set<E> values = EnumSet.noneOf(enumType);
        for (Object item : list) {
            try {
                values.add(Enum.valueOf(enumType, String.valueOf(item)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return values;
    }

    private ControlPlaneConfigKey scheduleKey(SyncType syncType) {
        return switch (syncType) {
            case CARDS -> ControlPlaneConfigKey.SYNC_CARDS_SCHEDULE_DELAY;
            case STOCKS -> ControlPlaneConfigKey.SYNC_STOCKS_SCHEDULE_DELAY;
            case ANALYTICS -> ControlPlaneConfigKey.SYNC_ANALYTICS_SCHEDULE_DELAY;
        };
    }

    private ControlPlaneConfigKey staleKey(SyncType syncType) {
        return switch (syncType) {
            case CARDS -> ControlPlaneConfigKey.SYNC_CARDS_STALE_AFTER;
            case STOCKS -> ControlPlaneConfigKey.SYNC_STOCKS_STALE_AFTER;
            case ANALYTICS -> ControlPlaneConfigKey.SYNC_ANALYTICS_STALE_AFTER;
        };
    }
}
