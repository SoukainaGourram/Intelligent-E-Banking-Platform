package net.gourram.ebankchatbot.controllers;

import net.gourram.ebankchatbot.agents.EbankAgent;
import net.gourram.ebankchatbot.services.TelegramCreditFlowService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
public class ChatController {

    private final EbankAgent ebankAgent;
    private final TelegramCreditFlowService telegramCreditFlowService;

    public ChatController(EbankAgent ebankAgent, TelegramCreditFlowService telegramCreditFlowService) {
        this.ebankAgent = ebankAgent;
        this.telegramCreditFlowService = telegramCreditFlowService;
    }

    @GetMapping("/chat")
    public String chat(@RequestParam(defaultValue = "Bonjour") String query,
                       @RequestParam(defaultValue = "web") String conversationId) {
        return ebankAgent.chat(query, conversationId);
    }

    /**
     * Endpoint de test local permettant de simuler exactement le parcours Telegram
     * (liaison /link, dépôt /credit avec confirmation explicite, annulation, /mes-demandes).
     */
    @PostMapping("/telegram/simulate")
    public Map<String, String> simulateTelegram(@RequestBody Map<String, String> body) {
        String chatId = body.getOrDefault("chatId", "demo-chat");
        String text = body.getOrDefault("text", "");
        String reply = telegramCreditFlowService.handleMessage(chatId, text);
        return Map.of("chatId", chatId, "reply", reply);
    }
}
