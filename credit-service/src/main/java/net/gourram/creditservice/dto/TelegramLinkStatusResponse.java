package net.gourram.creditservice.dto;

import java.time.Instant;

public record TelegramLinkStatusResponse(boolean linked, String telegramChatId, Instant linkedAt) {
}
