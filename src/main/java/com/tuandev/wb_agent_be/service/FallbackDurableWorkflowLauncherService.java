package com.tuandev.wb_agent_be.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "workflows.temporal", name = "enabled", havingValue = "false")
public class FallbackDurableWorkflowLauncherService implements DurableWorkflowLauncherService {

    private final ShopSyncOrchestratorService shopSyncOrchestratorService;
    private final MonitoringLoopService monitoringLoopService;
    private final ResearchIngestionService researchIngestionService;
    private final ObjectProvider<ActionOutcomeService> actionOutcomeServiceProvider;

    @Override
    public void launchShopBootstrapWorkflow(Long shopId, Long initiatedByUserId) {
        shopSyncOrchestratorService.enqueueInitialSync(shopId);
    }

    @Override
    public boolean launchMonitoringCycleWorkflow(Long shopId, String reason) {
        monitoringLoopService.runMonitoringCycle(shopId);
        return true;
    }

    @Override
    public boolean launchResearchSourceRefreshWorkflow(Long sourceId, String reason) {
        researchIngestionService.ingestSourceAsSystem(sourceId);
        return true;
    }

    @Override
    public boolean launchDelayedOutcomeReevaluationWorkflow(Long outcomeId, String reason) {
        actionOutcomeServiceProvider.getObject().runDelayedReevaluation(outcomeId);
        return true;
    }
}
