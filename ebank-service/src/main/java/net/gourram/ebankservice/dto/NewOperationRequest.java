package net.gourram.ebankservice.dto;

import net.gourram.ebankservice.entities.OperationType;

public record NewOperationRequest(OperationType type, double amount, String description) {
}
