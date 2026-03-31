package com.tuandev.wb_agent_be.workflow.bootstrap;

import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.StocksSyncService;
import com.tuandev.wb_agent_be.service.WorkflowInstanceService;
import io.temporal.failure.ApplicationFailure;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ShopBootstrapActivitiesImpl implements ShopBootstrapActivities {

    private final ShopService shopService;
    private final CardsSyncService cardsSyncService;
    private final StocksSyncService stocksSyncService;
    private final AnalyticsSyncService analyticsSyncService;
    private final WorkflowInstanceService workflowInstanceService;
    private final WbSyncStateRepository syncStateRepository;

    @Override
    public void validateShopActive(Long shopId) {
        if (shopService.getShopOrThrow(shopId).getStatus() != ShopStatus.ACTIVE) {
            throw ApplicationFailure.newNonRetryableFailure("Shop is not active", "shop_not_active");
        }
    }

    @Override
    public WorkflowStepResult runCardsSyncIfNeeded(ShopBootstrapWorkflowInput input) {
        if (isSyncCompleted(input.shopId(), SyncType.CARDS)) {
            return new WorkflowStepResult("cards", "SKIPPED");
        }
        try {
            cardsSyncService.syncCardsForShop(input.shopId(), input.cardsLimit(), Boolean.TRUE.equals(input.cardsOnePage()));
            return new WorkflowStepResult("cards", "COMPLETED");
        } catch (Exception ex) {
            throw classify(ex);
        }
    }

    @Override
    public WorkflowStepResult runStocksSyncIfNeeded(ShopBootstrapWorkflowInput input) {
        if (isSyncCompleted(input.shopId(), SyncType.STOCKS)) {
            return new WorkflowStepResult("stocks", "SKIPPED");
        }
        try {
            stocksSyncService.syncStocksForShop(input.shopId(), input.stocksSizeLimit(), input.stocksWarehouseLimit());
            return new WorkflowStepResult("stocks", "COMPLETED");
        } catch (Exception ex) {
            throw classify(ex);
        }
    }

    @Override
    public WorkflowStepResult runAnalyticsSyncIfNeeded(ShopBootstrapWorkflowInput input) {
        if (isSyncCompleted(input.shopId(), SyncType.ANALYTICS)) {
            return new WorkflowStepResult("analytics", "SKIPPED");
        }
        try {
            analyticsSyncService.syncAnalyticsForShop(
                    input.shopId(),
                    input.analyticsLimit(),
                    input.analyticsPeriodDays(),
                    Boolean.TRUE.equals(input.analyticsOnePage())
            );
            return new WorkflowStepResult("analytics", "COMPLETED");
        } catch (Exception ex) {
            throw classify(ex);
        }
    }

    @Override
    public void markRunning(String workflowId, String currentStep) {
        workflowInstanceService.markRunning(workflowId, currentStep);
    }

    @Override
    public void markCompleted(String workflowId, String currentStep) {
        workflowInstanceService.markCompleted(workflowId, currentStep);
    }

    @Override
    public void markFailed(String workflowId, String currentStep, String reason) {
        workflowInstanceService.markFailed(workflowId, currentStep, reason);
    }

    private boolean isSyncCompleted(Long shopId, SyncType syncType) {
        return syncStateRepository.findByShopIdAndSyncName(shopId, syncType.syncName())
                .filter(state -> state.getStatus() == SyncStatus.COMPLETED && state.getLastSuccessfulSyncAt() != null)
                .isPresent();
    }

    private RuntimeException classify(Exception ex) {
        if (ex instanceof ApplicationFailure applicationFailure) {
            return applicationFailure;
        }
        if (ex instanceof ResponseStatusException responseStatusException) {
            HttpStatus status = HttpStatus.resolve(responseStatusException.getStatusCode().value());
            if (status == HttpStatus.BAD_REQUEST || status == HttpStatus.NOT_FOUND || status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN) {
                return ApplicationFailure.newNonRetryableFailure(safeMessage(responseStatusException), "non_retryable_sync_failure");
            }
        }
        return ex instanceof RuntimeException runtimeException ? runtimeException : new RuntimeException(ex);
    }

    private String safeMessage(ResponseStatusException ex) {
        return ex.getReason() == null || ex.getReason().isBlank() ? "Workflow activity failed" : ex.getReason();
    }
}
