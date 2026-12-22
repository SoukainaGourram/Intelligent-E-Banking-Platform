package net.gourram.ebankchatbot.services;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.Optional;

@Service
public class TelegramLinkClient {

    private final RestClient restClient;
    private final String botApiKey;

    public TelegramLinkClient(
            @Value("${app.gateway.url:http://localhost:8888}") String gatewayUrl,
            @Value("${app.bot.api-key:ebank-internal-bot-key}") String botApiKey
    ) {
        this.restClient = RestClient.builder()
                .baseUrl(gatewayUrl)
                .build();
        this.botApiKey = botApiKey;
    }

    public String verifyAndLink(String code, String telegramChatId) {
        Map<String, String> response = restClient.post()
                .uri("/credits/internal/telegram/verify")
                .header("X-Bot-Api-Key", botApiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("code", code, "telegramChatId", telegramChatId))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
        if (response == null || !response.containsKey("clientId")) {
            throw new IllegalStateException("Réponse inattendue lors de l'association Telegram");
        }
        return response.get("clientId");
    }

    public Optional<String> findLinkedClientId(String telegramChatId) {
        try {
            Map<String, String> response = restClient.get()
                    .uri("/credits/internal/telegram/{chatId}", telegramChatId)
                    .header("X-Bot-Api-Key", botApiKey)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
            if (response == null) {
                return Optional.empty();
            }
            return Optional.ofNullable(response.get("clientId"));
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
