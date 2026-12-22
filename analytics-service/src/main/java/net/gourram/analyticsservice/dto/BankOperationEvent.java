package net.gourram.analyticsservice.dto;

import java.time.Instant;

public record BankOperationEvent(
        String operationId,
        String accountId,
        long customerId,
        String type,
        double amount,
        String description,
        Instant timestamp
) {
}
