package net.gourram.creditservice.dto;

public record DecisionRequest(boolean accepted, String reason) {
}
