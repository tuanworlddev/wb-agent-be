package com.tuandev.wb_agent_be.service;

public interface DurableWorkflowLauncherService {

    void launchShopBootstrapWorkflow(Long shopId, Long initiatedByUserId);

    boolean launchMonitoringCycleWorkflow(Long shopId, String reason);

    boolean launchResearchSourceRefreshWorkflow(Long sourceId, String reason);

    boolean launchDelayedOutcomeReevaluationWorkflow(Long outcomeId, String reason);
}
