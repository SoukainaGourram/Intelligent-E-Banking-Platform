package net.gourram.creditservice.dto;

public record VerifyTelegramLinkRequest(String code, String telegramChatId) {
}
