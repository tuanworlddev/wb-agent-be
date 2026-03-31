package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.learning.LearningSummaryListResponse;
import com.tuandev.wb_agent_be.domain.dto.learning.LearningSummaryResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeReevaluationStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.LearningScopeType;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbLearningSummaryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbLearningSummaryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LearningSummaryService {

    private static final List<String> AVG_DELTA_FIELDS = List.of(
            "deltaOpenCount",
            "deltaOrderCount",
            "deltaBuyoutCount",
            "deltaUnits",
            "deltaAddToCartPercent",
            "deltaCartToOrderPercent"
    );

    private final ShopService shopService;
    private final WbActionOutcomeRepository actionOutcomeRepository;
    private final WbLearningSummaryRepository learningSummaryRepository;

    @Transactional
    public LearningSummaryListResponse listSummaries(Long userId,
                                                     Long shopId,
                                                     LearningScopeType scopeType,
                                                     String scopeKey,
                                                     Double minSuccessRate,
                                                     Double maxNegativeRate,
                                                     int page,
                                                     int size) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        OffsetDateTime refreshedAt = OffsetDateTime.now();
        List<WbLearningSummaryEntity> refreshed = refreshLearningSummaryForShop(shopId);

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        String normalizedScopeKey = normalize(scopeKey);

        List<LearningSummaryResponse> filtered = refreshed.stream()
                .filter(summary -> scopeType == null || summary.getScopeType() == scopeType)
                .filter(summary -> normalizedScopeKey == null || summary.getScopeKey().equalsIgnoreCase(normalizedScopeKey))
                .filter(summary -> minSuccessRate == null || summary.getSuccessRate() >= minSuccessRate)
                .filter(summary -> maxNegativeRate == null || summary.getNegativeRate() <= maxNegativeRate)
                .sorted(Comparator.comparing(WbLearningSummaryEntity::getSuccessRate, Comparator.reverseOrder())
                        .thenComparing(WbLearningSummaryEntity::getUpdatedAt, Comparator.reverseOrder())
                        .thenComparing(WbLearningSummaryEntity::getScopeType)
                        .thenComparing(WbLearningSummaryEntity::getScopeKey))
                .map(this::toResponse)
                .toList();

        int fromIndex = Math.min(normalizedPage * normalizedSize, filtered.size());
        int toIndex = Math.min(fromIndex + normalizedSize, filtered.size());
        int totalPages = filtered.isEmpty() ? 0 : (int) Math.ceil((double) filtered.size() / normalizedSize);

        return new LearningSummaryListResponse(
                shopId,
                filtered.subList(fromIndex, toIndex),
                normalizedPage,
                normalizedSize,
                filtered.size(),
                totalPages,
                refreshedAt.toString()
        );
    }

    @Transactional
    public List<WbLearningSummaryEntity> refreshLearningSummaryForShop(Long shopId) {
        WbShopEntity shop = shopService.getShopOrThrow(shopId);
        List<WbActionOutcomeEntity> outcomes = actionOutcomeRepository.findAllByShopIdWithActionPlan(shopId);
        List<WbLearningSummaryEntity> existing = learningSummaryRepository.findByShop_ShopId(shopId);

        if (outcomes.isEmpty()) {
            if (!existing.isEmpty()) {
                learningSummaryRepository.deleteAll(existing);
            }
            return List.of();
        }

        Map<ScopeIdentifier, ScopeAccumulator> aggregates = new LinkedHashMap<>();
        for (WbActionOutcomeEntity outcome : outcomes) {
            if (outcome.getActionPlan() == null) {
                continue;
            }
            addOutcome(aggregates, new ScopeIdentifier(LearningScopeType.ACTION_TYPE, outcome.getActionType().name()), outcome);
            addOutcome(aggregates, new ScopeIdentifier(LearningScopeType.INTENT, outcome.getActionPlan().getIntent().name()), outcome);
            addOutcome(aggregates, new ScopeIdentifier(LearningScopeType.RISK_LEVEL, outcome.getActionPlan().getRiskLevel().name()), outcome);
        }

        OffsetDateTime now = OffsetDateTime.now();
        Map<ScopeIdentifier, WbLearningSummaryEntity> existingByScope = existing.stream()
                .collect(Collectors.toMap(
                        summary -> new ScopeIdentifier(summary.getScopeType(), summary.getScopeKey()),
                        summary -> summary,
                        (left, right) -> left,
                        LinkedHashMap::new
                ));

        List<WbLearningSummaryEntity> toSave = new ArrayList<>();
        for (Map.Entry<ScopeIdentifier, ScopeAccumulator> entry : aggregates.entrySet()) {
            ScopeIdentifier identifier = entry.getKey();
            ScopeAccumulator aggregate = entry.getValue();
            WbLearningSummaryEntity entity = existingByScope.remove(identifier);
            if (entity == null) {
                entity = new WbLearningSummaryEntity();
                entity.setShop(shop);
                entity.setScopeType(identifier.scopeType());
                entity.setScopeKey(identifier.scopeKey());
            }

            entity.setSuccessCount(aggregate.successCount);
            entity.setNoEffectCount(aggregate.noEffectCount);
            entity.setNegativeCount(aggregate.negativeCount);
            entity.setInconclusiveCount(aggregate.inconclusiveCount);
            entity.setSuccessRate(rate(aggregate.successCount, aggregate.conclusiveTotal()));
            entity.setNegativeRate(rate(aggregate.negativeCount, aggregate.conclusiveTotal()));
            entity.setAvgDeltaSummary(aggregate.toAverageDeltaSummary());
            entity.setLastEvaluatedAt(aggregate.lastEvaluatedAt);
            entity.setUpdatedAt(now);
            toSave.add(entity);
        }

        if (!existingByScope.isEmpty()) {
            learningSummaryRepository.deleteAll(existingByScope.values());
        }

        return learningSummaryRepository.saveAll(toSave).stream()
                .sorted(Comparator.comparing(WbLearningSummaryEntity::getScopeType)
                        .thenComparing(WbLearningSummaryEntity::getScopeKey))
                .toList();
    }

    @Transactional
    Map<ActionType, WbLearningSummaryEntity> refreshActionTypeSummaryMapForShop(Long shopId) {
        return refreshLearningSummaryForShop(shopId).stream()
                .filter(summary -> summary.getScopeType() == LearningScopeType.ACTION_TYPE)
                .map(summary -> Map.entry(parseActionType(summary.getScopeKey()), summary))
                .filter(entry -> entry.getKey() != null)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (left, right) -> left, LinkedHashMap::new));
    }

    private void addOutcome(Map<ScopeIdentifier, ScopeAccumulator> aggregates,
                            ScopeIdentifier identifier,
                            WbActionOutcomeEntity outcome) {
        aggregates.computeIfAbsent(identifier, unused -> new ScopeAccumulator()).add(outcome);
    }

    private LearningSummaryResponse toResponse(WbLearningSummaryEntity summary) {
        return new LearningSummaryResponse(
                summary.getId(),
                summary.getShop().getShopId(),
                summary.getScopeType(),
                summary.getScopeKey(),
                summary.getSuccessCount(),
                summary.getNoEffectCount(),
                summary.getNegativeCount(),
                summary.getInconclusiveCount(),
                summary.getSuccessRate(),
                summary.getNegativeRate(),
                summary.getAvgDeltaSummary(),
                format(summary.getLastEvaluatedAt()),
                format(summary.getUpdatedAt())
        );
    }

    private double rate(int numerator, int denominator) {
        if (denominator <= 0) {
            return 0D;
        }
        return round((double) numerator / denominator);
    }

    private double round(double value) {
        return Math.round(value * 10_000d) / 10_000d;
    }

    private String format(OffsetDateTime timestamp) {
        return timestamp == null ? null : timestamp.toString();
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private ActionType parseActionType(String scopeKey) {
        try {
            return ActionType.valueOf(scopeKey);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private Number number(Object value) {
        return value instanceof Number number ? number : null;
    }

    private final class ScopeAccumulator {
        private int successCount;
        private int noEffectCount;
        private int negativeCount;
        private int inconclusiveCount;
        private OffsetDateTime lastEvaluatedAt;
        private final Map<String, Double> deltaSums = new LinkedHashMap<>();
        private final Map<String, Integer> deltaCounts = new LinkedHashMap<>();
        private int riskImprovedTrueCount;
        private int riskImprovedObservedCount;

        void add(WbActionOutcomeEntity outcome) {
            ActionOutcomeEvaluationResult result = effectiveResult(outcome);
            if (result == null) {
                return;
            }
            switch (result) {
                case SUCCESS -> successCount++;
                case NO_EFFECT -> noEffectCount++;
                case NEGATIVE -> negativeCount++;
                case INCONCLUSIVE -> inconclusiveCount++;
            }
            OffsetDateTime effectiveEvaluatedAt = effectiveEvaluatedAt(outcome);
            if (lastEvaluatedAt == null || (effectiveEvaluatedAt != null && effectiveEvaluatedAt.isAfter(lastEvaluatedAt))) {
                lastEvaluatedAt = effectiveEvaluatedAt;
            }

            Map<String, Object> delta = effectiveDeltaMetrics(outcome);
            for (String field : AVG_DELTA_FIELDS) {
                Number value = number(delta.get(field));
                if (value == null) {
                    continue;
                }
                deltaSums.merge(field, value.doubleValue(), Double::sum);
                deltaCounts.merge(field, 1, Integer::sum);
            }

            Object riskImproved = delta.get("riskImproved");
            if (riskImproved instanceof Boolean improved) {
                riskImprovedObservedCount++;
                if (improved) {
                    riskImprovedTrueCount++;
                }
            }
        }

        int conclusiveTotal() {
            return successCount + noEffectCount + negativeCount;
        }

        Map<String, Object> toAverageDeltaSummary() {
            Map<String, Object> summary = new LinkedHashMap<>();
            for (String field : AVG_DELTA_FIELDS) {
                Integer count = deltaCounts.get(field);
                if (count == null || count == 0) {
                    continue;
                }
                summary.put("avg" + Character.toUpperCase(field.charAt(0)) + field.substring(1), round(deltaSums.get(field) / count));
            }
            if (riskImprovedObservedCount > 0) {
                summary.put("riskImprovedRate", round((double) riskImprovedTrueCount / riskImprovedObservedCount));
            }
            return summary;
        }

        private ActionOutcomeEvaluationResult effectiveResult(WbActionOutcomeEntity outcome) {
            if (outcome.getReevaluationStatus() == ActionOutcomeReevaluationStatus.COMPLETED
                    && outcome.getReevaluationResult() != null) {
                return outcome.getReevaluationResult();
            }
            return outcome.getEvaluationResult();
        }

        private OffsetDateTime effectiveEvaluatedAt(WbActionOutcomeEntity outcome) {
            if (outcome.getReevaluationStatus() == ActionOutcomeReevaluationStatus.COMPLETED
                    && outcome.getReevaluationAttemptedAt() != null) {
                return outcome.getReevaluationAttemptedAt();
            }
            return outcome.getEvaluatedAt();
        }

        private Map<String, Object> effectiveDeltaMetrics(WbActionOutcomeEntity outcome) {
            if (outcome.getReevaluationStatus() == ActionOutcomeReevaluationStatus.COMPLETED
                    && outcome.getReevaluationDeltaMetrics() != null) {
                return outcome.getReevaluationDeltaMetrics();
            }
            return Optional.ofNullable(outcome.getDeltaMetrics()).orElse(Map.of());
        }
    }

    private record ScopeIdentifier(LearningScopeType scopeType, String scopeKey) {
    }
}
