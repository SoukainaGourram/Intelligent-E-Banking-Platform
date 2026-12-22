package net.gourram.analyticsservice.controllers;

import net.gourram.analyticsservice.dto.AccountPeriodStats;
import net.gourram.analyticsservice.dto.AnalyticsSummaryResponse;
import net.gourram.analyticsservice.service.AnalyticsQueryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/analytics/operations")
public class AnalyticsRestController {

    private final AnalyticsQueryService analyticsQueryService;

    public AnalyticsRestController(AnalyticsQueryService analyticsQueryService) {
        this.analyticsQueryService = analyticsQueryService;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasRole('CONSEILLER')")
    public AnalyticsSummaryResponse summary() {
        return analyticsQueryService.getSummary();
    }

    @GetMapping("/accounts/{accountId}")
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<AccountPeriodStats> byAccount(@PathVariable String accountId) {
        return analyticsQueryService.getAccountPeriods(accountId);
    }
}
