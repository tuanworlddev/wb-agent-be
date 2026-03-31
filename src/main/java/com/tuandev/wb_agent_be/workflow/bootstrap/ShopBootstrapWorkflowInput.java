package com.tuandev.wb_agent_be.workflow.bootstrap;

public record ShopBootstrapWorkflowInput(
        Long shopId,
        Integer cardsLimit,
        Boolean cardsOnePage,
        Integer stocksSizeLimit,
        Integer stocksWarehouseLimit,
        Integer analyticsLimit,
        Integer analyticsPeriodDays,
        Boolean analyticsOnePage,
        Long initiatedByUserId
) {
}
