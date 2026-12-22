package net.gourram.ebankchatbot.services;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class TelegramBotService {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotService.class);

    private final TelegramCreditFlowService flowService;
    private final String botToken;
    private final boolean enabled;
    private final int pollTimeoutSeconds;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private ExecutorService executor;
    private RestClient telegramClient;
    private long offset = 0;

    public TelegramBotService(
            TelegramCreditFlowService flowService,
            @Value("${telegram.bot.token:}") String botToken,
            @Value("${telegram.bot.enabled:true}") boolean enabled,
            @Value("${telegram.bot.poll-timeout-seconds:20}") int pollTimeoutSeconds
    ) {
        this.flowService = flowService;
        this.botToken = botToken;
        this.enabled = enabled;
        this.pollTimeoutSeconds = pollTimeoutSeconds;
    }

    @PostConstruct
    public void start() {
        if (!enabled || botToken == null || botToken.isBlank()) {
            log.info("Telegram bot polling désactivé (definissez TELEGRAM_BOT_TOKEN pour l'activer).");
            return;
        }
        this.telegramClient = RestClient.builder()
                .baseUrl("https://api.telegram.org/bot" + botToken)
                .build();
        this.running.set(true);
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "telegram-poller");
            t.setDaemon(true);
            return t;
        });
        this.executor.submit(this::pollLoop);
        log.info("Telegram bot polling démarré.");
    }

    @PreDestroy
    public void stop() {
        running.set(false);
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private void pollLoop() {
        while (running.get()) {
            try {
                Map<String, Object> response = telegramClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/getUpdates")
                                .queryParam("offset", offset)
                                .queryParam("timeout", pollTimeoutSeconds)
                                .build())
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {});
                if (response == null || !(response.get("result") instanceof List<?> updates)) {
                    continue;
                }
                for (Object item : updates) {
                    if (!(item instanceof Map<?, ?> update)) {
                        continue;
                    }
                    Object updateIdObj = update.get("update_id");
                    if (updateIdObj instanceof Number n) {
                        offset = Math.max(offset, n.longValue() + 1);
                    }
                    if (!(update.get("message") instanceof Map<?, ?> message)) {
                        continue;
                    }
                    if (!(message.get("chat") instanceof Map<?, ?> chat)) {
                        continue;
                    }
                    Object chatIdObj = chat.get("id");
                    Object textObj = message.get("text");
                    if (chatIdObj == null || !(textObj instanceof String text)) {
                        continue;
                    }
                    String chatId = String.valueOf(chatIdObj);
                    String reply = flowService.handleMessage(chatId, text);
                    sendMessage(chatId, reply);
                }
            } catch (Exception e) {
                if (running.get()) {
                    log.warn("Erreur polling Telegram : {}", e.getMessage());
                    try {
                        Thread.sleep(3000);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
    }

    public void sendMessage(String chatId, String text) {
        if (telegramClient == null) {
            return;
        }
        telegramClient.post()
                .uri("/sendMessage")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("chat_id", chatId, "text", text))
                .retrieve()
                .toBodilessEntity();
    }
}
