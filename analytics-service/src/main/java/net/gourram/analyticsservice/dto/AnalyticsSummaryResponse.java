package net.gourram.analyticsservice.dto;

import java.util.List;

public record AnalyticsSummaryResponse(
        long totalOperations,
        double totalDebit,
        double totalCredit,
        long activeAccounts,
        List<AccountPeriodStats> periods
) {
}
