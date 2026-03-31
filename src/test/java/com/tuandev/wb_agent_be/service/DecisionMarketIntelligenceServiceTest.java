package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorInsightEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DecisionMarketIntelligenceServiceTest {

    @Mock
    private WbCompetitorInsightRepository competitorInsightRepository;
    @Mock
    private WbSeasonalOpportunityRepository seasonalOpportunityRepository;
    @Mock
    private WbAnalyticsProductHistoryRepository analyticsProductHistoryRepository;

    private DecisionMarketIntelligenceService service;

    @BeforeEach
    void setUp() {
        service = new DecisionMarketIntelligenceService(
                competitorInsightRepository,
                seasonalOpportunityRepository,
                analyticsProductHistoryRepository
        );
    }

    @Test
    void strategyProfile_extractsCompetitorAndTrendSignalsDeterministically() {
        when(competitorInsightRepository.findAllByShop_ShopId(41L)).thenReturn(List.of(
                competitorInsight(72, CompetitorPricePosition.CHEAPER, CompetitorStrength.STRONGER, CompetitorStrength.PARITY, CompetitorStrength.STRONGER),
                competitorInsight(61, CompetitorPricePosition.PREMIUM, CompetitorStrength.WEAKER, CompetitorStrength.PARITY, CompetitorStrength.WEAKER)
        ));
        when(seasonalOpportunityRepository.findAllByShop_ShopId(41L)).thenReturn(List.of(
                seasonal(SeasonalOpportunityType.IN_SEASON_BUT_STOCK_RISK, SeasonalTrendDirection.RISING),
                seasonal(SeasonalOpportunityType.PRE_SEASON_WARMUP, SeasonalTrendDirection.RISING)
        ));
        when(analyticsProductHistoryRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(41L)).thenReturn(List.of(
                history(LocalDate.of(2026, 3, 1), 10L, 1L),
                history(LocalDate.of(2026, 3, 7), 42L, 4L)
        ));

        DecisionMarketIntelligenceService.DecisionMarketProfile profile = service.strategyProfile(41L, StrategyType.RECOVERY);

        assertEquals(4, profile.priorityAdjustment());
        assertEquals(4, profile.competitorSignalStrength());
        assertEquals(4, profile.marketTrendSignalStrength());
        assertTrue(profile.competitorInfluenceSummary().contains("cheaper"));
        assertTrue(profile.marketTrendSummary().contains("rising"));
    }

    @Test
    void recommendationProfile_usesDecliningTrendToReduceSeasonalPriority() {
        when(competitorInsightRepository.findAllByShop_ShopId(55L)).thenReturn(List.of());
        when(seasonalOpportunityRepository.findAllByShop_ShopId(55L)).thenReturn(List.of(
                seasonal(SeasonalOpportunityType.POST_SEASON_DEPRIORITIZE, SeasonalTrendDirection.FALLING)
        ));
        when(analyticsProductHistoryRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(55L)).thenReturn(List.of(
                history(LocalDate.of(2026, 3, 1), 50L, 4L),
                history(LocalDate.of(2026, 3, 7), 20L, 1L)
        ));

        DecisionMarketIntelligenceService.DecisionMarketProfile profile =
                service.recommendationProfile(55L, AiAnalysisIntent.SEASONAL_OPPORTUNITIES);

        assertEquals(-1, profile.priorityAdjustment());
        assertEquals(0, profile.competitorSignalStrength());
        assertTrue(profile.marketTrendSummary().contains("declining"));
    }

    private WbCompetitorInsightEntity competitorInsight(int score,
                                                        CompetitorPricePosition pricePosition,
                                                        CompetitorStrength contentStrength,
                                                        CompetitorStrength imageStrength,
                                                        CompetitorStrength reviewStrength) {
        WbCompetitorInsightEntity entity = new WbCompetitorInsightEntity();
        entity.setScore(score);
        entity.setPricePosition(pricePosition);
        entity.setContentStrength(contentStrength);
        entity.setImageStrength(imageStrength);
        entity.setReviewStrength(reviewStrength);
        return entity;
    }

    private WbSeasonalOpportunityEntity seasonal(SeasonalOpportunityType type, SeasonalTrendDirection direction) {
        WbSeasonalOpportunityEntity entity = new WbSeasonalOpportunityEntity();
        entity.setSeasonalType(type);
        entity.setTrendDirection(direction);
        return entity;
    }

    private WbAnalyticsProductHistoryEntity history(LocalDate date, long opens, long orders) {
        WbAnalyticsProductHistoryEntity entity = new WbAnalyticsProductHistoryEntity();
        entity.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        entity.setBucketDate(date);
        entity.setOpenCount(opens);
        entity.setOrderCount(orders);
        return entity;
    }
}
