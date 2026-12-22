package net.gourram.creditservice.dto;

import java.time.Instant;

public record TelegramLinkCodeResponse(String code, Instant expiresAt) {
}
