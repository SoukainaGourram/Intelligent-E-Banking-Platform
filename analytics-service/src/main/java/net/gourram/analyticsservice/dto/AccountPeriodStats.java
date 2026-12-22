package net.gourram.analyticsservice.dto;

import java.time.Instant;

public record AccountPeriodStats(
        String accountId,
        Instant windowStart,
        Instant windowEnd,
        long operationCount,
        long debitCount,
        long creditCount,
        double totalDebit,
        double totalCredit,
        double netAmount
) {
    public static AccountPeriodStats empty(String accountId) {
        return new AccountPeriodStats(accountId, null, null, 0L, 0L, 0L, 0.0, 0.0, 0.0);
    }

    public AccountPeriodStats accumulate(BankOperationEvent event) {
        boolean isDebit = "DEBIT".equalsIgnoreCase(event.type());
        long nextDebitCount = debitCount + (isDebit ? 1 : 0);
        long nextCreditCount = creditCount + (isDebit ? 0 : 1);
        double nextTotalDebit = totalDebit + (isDebit ? event.amount() : 0.0);
        double nextTotalCredit = totalCredit + (isDebit ? 0.0 : event.amount());
        return new AccountPeriodStats(
                event.accountId() != null ? event.accountId() : accountId,
                windowStart,
                windowEnd,
                operationCount + 1,
                nextDebitCount,
                nextCreditCount,
                nextTotalDebit,
                nextTotalCredit,
                nextTotalCredit - nextTotalDebit
        );
    }

    public AccountPeriodStats withWindow(Instant start, Instant end) {
        return new AccountPeriodStats(
                accountId,
                start,
                end,
                operationCount,
                debitCount,
                creditCount,
                totalDebit,
                totalCredit,
                netAmount
        );
    }
}
