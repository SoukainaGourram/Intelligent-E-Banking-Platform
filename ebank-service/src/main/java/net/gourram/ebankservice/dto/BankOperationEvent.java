package net.gourram.ebankservice.dto;

import net.gourram.ebankservice.entities.OperationType;

import java.time.Instant;

public record BankOperationEvent(
        String operationId,
        String accountId,
        long customerId,
        OperationType type,
        double amount,
        String description,
        Instant timestamp
) {
}
